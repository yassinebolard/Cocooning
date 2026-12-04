#!/usr/bin/env bash
# Installe ou met à jour le serveur Cocooning sur une machine Debian 12 ou 13 : un serveur loué
# (VPS OVHcloud ou autre) ou un mini-PC à la maison. Guides : docs/guides/03-serveur-ovh.md et
# docs/guides/02-serveur-maison.md.
#
# En root, depuis le dossier extrait du paquet cocooning-deploiement.tar :
#   cp debian/debian.conf.example debian/debian.conf && nano debian/debian.conf
#   bash debian/installer.sh
#
# Ce que le script met en place :
#   - le serveur Cocooning (Java, service systemd, sauvegarde chiffrée) via conteneur/installer.sh ;
#   - ntfy, si DOMAINE_NTFY est rempli, via conteneur/installer-ntfy.sh ;
#   - Caddy, qui obtient et renouvelle seul les certificats HTTPS (Let's Encrypt) ;
#   - un pare-feu (ufw) qui n'ouvre que SSH (22), HTTP (80) et HTTPS (443).
# Le serveur Cocooning et ntfy n'écoutent que sur la machine elle-même : seul Caddy les joint.
# Peut être relancé sans risque (mise à jour) : configuration et données sont gardées.
set -euo pipefail

etape() { printf '\n\033[1m==> %s\033[0m\n' "$*"; }
erreur() { printf '\n\033[31mERREUR : %s\033[0m\n' "$*" >&2; exit 1; }

PAQUET="$(cd "$(dirname "$0")/.." && pwd)"
CONF_LOCALE="$PAQUET/debian/debian.conf"
CONF_GARDEE=/etc/cocooning/debian.conf

[ "$(id -u)" -eq 0 ] || erreur "à lancer en root : sudo bash debian/installer.sh"
# shellcheck source=/dev/null
. /etc/os-release
[ "${ID:-}" = "debian" ] || erreur "ce script est fait pour Debian 12 ou 13 (trouvé : ${PRETTY_NAME:-inconnu})."
case "${VERSION_ID:-}" in 12|13) ;; *) erreur "Debian 12 ou 13 attendu (trouvé : ${PRETTY_NAME:-inconnu}).";; esac

# Réglages : debian/debian.conf du paquet, sinon ceux gardés lors de la première installation.
if [ -f "$CONF_LOCALE" ]; then
    CONF="$CONF_LOCALE"
elif [ -f "$CONF_GARDEE" ]; then
    CONF="$CONF_GARDEE"
    echo "Réglages repris de $CONF_GARDEE (installation précédente)."
else
    erreur "réglages absents. Les créer : cp debian/debian.conf.example debian/debian.conf && nano debian/debian.conf"
fi
# shellcheck source=/dev/null
source "$CONF"
[ -n "${DOMAINE_COCOONING:-}" ] || erreur "DOMAINE_COCOONING est vide dans $CONF."
case "$DOMAINE_COCOONING" in *exemple.fr) erreur "DOMAINE_COCOONING vaut encore l'exemple : mettre votre vrai nom de domaine dans $CONF.";; esac
[ -f "$PAQUET/cocooning-serveur.tar" ] || erreur "cocooning-serveur.tar manque : lancer ce script depuis le dossier extrait de cocooning-deploiement.tar."

etape "Vérification du nom de domaine"
apt-get update -q
apt-get -y -q install --no-install-recommends curl ca-certificates dnsutils >/dev/null
IP_PUBLIQUE="$(curl -4 -fsS --max-time 10 https://api.ipify.org || true)"
IP_DOMAINE="$(dig +short A "$DOMAINE_COCOONING" | tail -n 1)"
echo "Adresse publique de cette machine : ${IP_PUBLIQUE:-inconnue}"
echo "Adresse de $DOMAINE_COCOONING      : ${IP_DOMAINE:-aucune}"
if [ -z "$IP_DOMAINE" ]; then
    erreur "$DOMAINE_COCOONING ne pointe vers rien. Créer l'enregistrement A chez votre fournisseur de domaine (guide, étape « Nom de domaine »), attendre quelques minutes, puis relancer."
elif [ -n "$IP_PUBLIQUE" ] && [ "$IP_DOMAINE" != "$IP_PUBLIQUE" ]; then
    echo "ATTENTION : le domaine ne pointe pas vers cette machine. Normal derrière la box (mini-PC) ou un proxy ;"
    echo "sinon, corriger l'enregistrement A, sans quoi le certificat HTTPS ne pourra pas être obtenu."
fi

etape "Fuseau horaire : ${FUSEAU:-Europe/Paris}"
timedatectl set-timezone "${FUSEAU:-Europe/Paris}" 2>/dev/null || ln -sf "/usr/share/zoneinfo/${FUSEAU:-Europe/Paris}" /etc/localtime

etape "Pare-feu : SSH, HTTP et HTTPS seulement"
apt-get -y -q install --no-install-recommends ufw iproute2 >/dev/null
ufw allow OpenSSH >/dev/null
# Un SSH sur un autre port que 22 reste joignable : on ouvre aussi le port où il écoute vraiment.
for port in $(ss -Htlnp 2>/dev/null | awk '/"sshd"/ { n = split($4, a, ":"); print a[n] }' | sort -u); do
    ufw allow "$port/tcp" >/dev/null
done
ufw allow 80/tcp >/dev/null
ufw allow 443/tcp >/dev/null
ufw --force enable >/dev/null
ufw status | sed -n '1,14p'

etape "Préparation de l'installation"
CIBLE=/root/installation
rm -rf "$CIBLE"
install -d -m 0700 "$CIBLE"
cp "$PAQUET"/conteneur/* "$PAQUET/server.conf.example" "$PAQUET/cocooning-serveur.tar" "$CIBLE/"
# Les scripts de conteneur/ lisent lxc.conf : on y met les seules valeurs qui servent ici.
# IP_NPM vide : pas de pare-feu nftables du conteneur, ufw s'en charge plus bas.
cat > "$CIBLE/lxc.conf" <<FIN
CTID=local
NOM=cocooning
IP_NPM=
DOMAINE_COCOONING=$DOMAINE_COCOONING
DOMAINE_NTFY=${DOMAINE_NTFY:-}
FUSEAU=${FUSEAU:-Europe/Paris}
FIN

bash "$CIBLE/installer.sh"
if [ -n "${DOMAINE_NTFY:-}" ]; then
    bash "$CIBLE/installer-ntfy.sh"
fi
install -d -o root -g cocooning -m 0750 /etc/cocooning
[ "$CONF" = "$CONF_GARDEE" ] || install -m 0600 "$CONF" "$CONF_GARDEE"

etape "Serveur Cocooning et ntfy réservés à la machine (derrière Caddy)"
SERVEUR_CONF=/etc/cocooning/server.conf
sed -i \
    -e 's|^    hote = "0.0.0.0"$|    hote = "127.0.0.1"|' \
    -e 's|^    enTeteAdresseClient = "CF-Connecting-IP"$|    enTeteAdresseClient = ""|' \
    "$SERVEUR_CONF"
grep -q '^    hote = "127.0.0.1"$' "$SERVEUR_CONF" || erreur "hote = \"127.0.0.1\" n'a pas pu être écrit dans $SERVEUR_CONF."
if [ -n "${DOMAINE_NTFY:-}" ] && [ -f /etc/ntfy/server.yml ]; then
    sed -i 's|^listen-http: ":2586"$|listen-http: "127.0.0.1:2586"|' /etc/ntfy/server.yml
    systemctl restart ntfy
fi
systemctl restart cocooning

etape "Caddy (HTTPS automatique)"
apt-get -y -q install --no-install-recommends caddy
{
    if [ -n "${EMAIL_CERTIFICATS:-}" ]; then
        printf '{\n\temail %s\n}\n\n' "$EMAIL_CERTIFICATS"
    fi
    cat <<FIN
# Écrit par deploiement/debian/installer.sh : modifier debian.conf et relancer plutôt que ce fichier.
$DOMAINE_COCOONING {
	request_body {
		max_size 16MB
	}
	reverse_proxy 127.0.0.1:8080 {
		flush_interval -1
	}
}
FIN
    if [ -n "${DOMAINE_NTFY:-}" ]; then
        cat <<FIN

$DOMAINE_NTFY {
	request_body {
		max_size 1MB
	}
	reverse_proxy 127.0.0.1:2586 {
		flush_interval -1
	}
}
FIN
    fi
} > /etc/caddy/Caddyfile
caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile >/dev/null || erreur "Caddyfile refusé (voir ci-dessus)."
systemctl enable caddy >/dev/null 2>&1
systemctl reload caddy 2>/dev/null || systemctl restart caddy

etape "Vérification de bout en bout"
ok=""
for i in $(seq 1 30); do
    if curl -fsS --max-time 5 "https://$DOMAINE_COCOONING/sante" >/dev/null 2>&1; then ok=1; break; fi
    sleep 4
done
if [ -n "$ok" ]; then
    echo "https://$DOMAINE_COCOONING/sante répond : le serveur est joignable en HTTPS."
else
    echo "ATTENTION : https://$DOMAINE_COCOONING/sante ne répond pas encore."
    echo "Le serveur tourne (curl http://127.0.0.1:8080/sante), mais le certificat ou le nom de domaine bloque."
    echo "Voir : journalctl -u caddy -n 40 --no-pager   (guide : 10-faq-depannage.md)"
fi

echo
echo "Installation terminée."
echo "Pour l'appli (config/cocooning.properties ou secrets GitHub) :"
echo "  serveur.adresse=https://$DOMAINE_COCOONING"
[ -n "${DOMAINE_NTFY:-}" ] && echo "  reveil.ntfy.adresse=https://$DOMAINE_NTFY"
echo
echo "Une fois vos deux téléphones reliés, fermez la création d'espaces :"
echo "  sed -i 's/creationOuverte = true/creationOuverte = false/' $SERVEUR_CONF && systemctl restart cocooning"
