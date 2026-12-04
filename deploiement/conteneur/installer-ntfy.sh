#!/usr/bin/env bash
# Installe ou met à jour ntfy dans le conteneur (dépôt APT officiel, archive.ntfy.sh), crée le
# compte du serveur Cocooning et son jeton, puis branche le serveur dessus. Lancé par
# proxmox/deployer.sh quand DOMAINE_NTFY est rempli dans lxc.conf. Peut être relancé.
set -euo pipefail
ICI="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=/dev/null
source "$ICI/lxc.conf"

CONF=/etc/cocooning/server.conf
COMPTE=cocooning-serveur
etape() { printf '\n\033[1m==> [conteneur] %s\033[0m\n' "$*"; }
erreur() { printf '\n\033[31mERREUR : %s\033[0m\n' "$*" >&2; exit 1; }

[ -n "${DOMAINE_NTFY:-}" ] || erreur "DOMAINE_NTFY est vide dans lxc.conf."

etape "Dépôt APT de ntfy"
if [ ! -f /etc/apt/sources.list.d/ntfy.list ]; then
    install -d -m 0755 /etc/apt/keyrings
    curl -fsSL -o /etc/apt/keyrings/ntfy.gpg https://archive.ntfy.sh/apt/keyring.gpg
    echo "deb [arch=amd64 signed-by=/etc/apt/keyrings/ntfy.gpg] https://archive.ntfy.sh/apt stable main" \
        > /etc/apt/sources.list.d/ntfy.list
fi
export DEBIAN_FRONTEND=noninteractive
apt-get update -q
apt-get -y -q install ntfy

etape "Configuration de ntfy (/etc/ntfy/server.yml)"
sed "s|__DOMAINE_NTFY__|$DOMAINE_NTFY|g" "$ICI/ntfy-server.yml" > /etc/ntfy/server.yml
chmod 0644 /etc/ntfy/server.yml
install -d -o ntfy -g ntfy -m 0750 /var/lib/ntfy /var/cache/ntfy
systemctl enable ntfy >/dev/null 2>&1
systemctl restart ntfy
for i in $(seq 1 15); do
    if curl -fsS --max-time 2 http://127.0.0.1:2586/v1/health >/dev/null 2>&1; then break; fi
    [ "$i" -eq 15 ] && erreur "ntfy ne répond pas. Voir : journalctl -u ntfy -n 50"
    sleep 2
done
echo "ntfy répond sur le port 2586."

etape "Compte et jeton du serveur Cocooning"
if grep -qE '^      jeton = "tk_' "$CONF"; then
    echo "Jeton déjà en place dans $CONF : gardé."
else
    if ! ntfy user list 2>&1 | grep -q "user $COMPTE"; then
        # Mot de passe aléatoire jamais utilisé : le serveur se sert seulement du jeton.
        if ! NTFY_PASSWORD="$(head -c 32 /dev/urandom | base64 | tr -d '/+=')" ntfy user add "$COMPTE" </dev/null; then
            erreur "compte ntfy non créé. À la main : pct enter $CTID, puis ntfy user add $COMPTE (taper deux fois un mot de passe au hasard), exit, et relancer bash proxmox/deployer.sh"
        fi
    fi
    ntfy access "$COMPTE" '*' write-only
    JETON="$(ntfy token add --label=serveur-cocooning "$COMPTE" 2>&1 | grep -o 'tk_[A-Za-z0-9]*' | head -n 1)"
    [ -n "$JETON" ] || erreur "jeton ntfy non obtenu. À la main : ntfy token add $COMPTE, puis l'écrire dans $CONF (jeton = \"tk_...\")."
    sed -i \
        -e 's|^      url = ""$|      url = "http://127.0.0.1:2586"|' \
        -e "s|^      jeton = \"\"\$|      jeton = \"$JETON\"|" \
        "$CONF"
    grep -qF "jeton = \"$JETON\"" "$CONF" || erreur "le jeton n'a pas pu être écrit dans $CONF."
    echo "Jeton créé et écrit dans $CONF."
    # Les commandes ntfy ci-dessus tournent en root : la base des comptes doit rester à ntfy.
    chown -R ntfy:ntfy /var/lib/ntfy
    systemctl restart ntfy
fi
grep -qE '^      url = "http' "$CONF" || erreur "reveil.ntfy.url est vide dans $CONF."

systemctl restart cocooning
echo "ntfy est prêt. Dans l'appli : reveil.ntfy.adresse=https://$DOMAINE_NTFY"
