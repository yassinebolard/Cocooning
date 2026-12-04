#!/usr/bin/env bash
# Installation ou mise à jour du serveur Cocooning, DANS le conteneur. Lancé par
# proxmox/deployer.sh depuis /root/installation ; peut être relancé sans risque.
# Ne remplace jamais une configuration ni des données déjà en place.
set -euo pipefail
ICI="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=/dev/null
source "$ICI/lxc.conf"

CONF=/etc/cocooning/server.conf
DONNEES=/var/lib/cocooning
etape() { printf '\n\033[1m==> [conteneur] %s\033[0m\n' "$*"; }
erreur() { printf '\n\033[31mERREUR : %s\033[0m\n' "$*" >&2; exit 1; }

etape "Paquets Debian (Java, SQLite, age, pare-feu, mises à jour de sécurité)"
export DEBIAN_FRONTEND=noninteractive
apt-get update -q
apt-get -y -q full-upgrade
apt-get -y -q install --no-install-recommends \
    default-jre-headless sqlite3 age curl ca-certificates gnupg nftables unattended-upgrades
java -version 2>&1 | head -n 1
# Mises à jour de sécurité automatiques, chaque jour.
cat > /etc/apt/apt.conf.d/20auto-upgrades <<'FIN'
APT::Periodic::Update-Package-Lists "1";
APT::Periodic::Unattended-Upgrade "1";
FIN

etape "Utilisateur cocooning et dossiers"
if ! id -u cocooning >/dev/null 2>&1; then
    useradd --system --home-dir "$DONNEES" --no-create-home --shell /usr/sbin/nologin cocooning
fi
install -d -o cocooning -g cocooning -m 0750 "$DONNEES" "$DONNEES/medias"
install -d -o root -g root -m 0700 "$DONNEES/sauvegardes"
install -d -o root -g cocooning -m 0750 /etc/cocooning

etape "Programme du serveur (/opt/cocooning)"
rm -rf /opt/cocooning.nouveau
mkdir -p /opt/cocooning.nouveau
tar -xf "$ICI/cocooning-serveur.tar" -C /opt/cocooning.nouveau --strip-components=1
[ -x /opt/cocooning.nouveau/bin/cocooning-serveur ] || erreur "paquet du serveur illisible."
systemctl stop cocooning 2>/dev/null || true
rm -rf /opt/cocooning.precedent
if [ -d /opt/cocooning ]; then
    # L'ancienne version reste à côté, pour revenir en arrière en cas de souci.
    mv /opt/cocooning /opt/cocooning.precedent
fi
mv /opt/cocooning.nouveau /opt/cocooning
chown -R root:root /opt/cocooning

etape "Configuration ($CONF)"
if [ -f "$CONF" ]; then
    echo "Déjà en place : gardée telle quelle."
else
    # Le modèle commenté du dépôt, avec les quatre valeurs propres au conteneur.
    sed -e 's|^    hote = "127.0.0.1"$|    hote = "0.0.0.0"|' \
        -e 's|^    derriereProxy = false$|    derriereProxy = true|' \
        -e "s|^    base = \"donnees/cocooning.db\"\$|    base = \"$DONNEES/cocooning.db\"|" \
        -e "s|^    medias = \"donnees/medias\"\$|    medias = \"$DONNEES/medias\"|" \
        "$ICI/server.conf.example" > "$CONF"
    for attendu in 'hote = "0.0.0.0"' 'derriereProxy = true' "base = \"$DONNEES/cocooning.db\"" "medias = \"$DONNEES/medias\""; do
        grep -qF "$attendu" "$CONF" || erreur "« $attendu » n'a pas pu être écrit dans $CONF (modèle changé ?)."
    done
    echo "Créée depuis server.conf.example."
fi
chown root:cocooning "$CONF"
chmod 0640 "$CONF"

etape "Service systemd cocooning"
install -m 0644 "$ICI/cocooning.service" /etc/systemd/system/cocooning.service
systemctl daemon-reload
systemctl enable cocooning >/dev/null 2>&1
systemctl restart cocooning
for i in $(seq 1 30); do
    if curl -fsS --max-time 2 http://127.0.0.1:8080/sante >/dev/null 2>&1; then break; fi
    [ "$i" -eq 30 ] && erreur "le serveur ne répond pas. Voir : journalctl -u cocooning -n 50"
    sleep 2
done
echo "Le serveur répond sur le port 8080."

etape "Sauvegarde quotidienne chiffrée (outils)"
install -m 0755 "$ICI/sauvegarder.sh" /usr/local/sbin/cocooning-sauvegarder
install -m 0755 "$ICI/creer-cle-sauvegarde.sh" /usr/local/sbin/cocooning-creer-cle-sauvegarde
install -m 0755 "$ICI/restaurer.sh" /usr/local/sbin/cocooning-restaurer
install -m 0644 "$ICI/cocooning-sauvegarde.service" /etc/systemd/system/cocooning-sauvegarde.service
install -m 0644 "$ICI/cocooning-sauvegarde.timer" /etc/systemd/system/cocooning-sauvegarde.timer
if [ ! -f /etc/cocooning/sauvegarde.conf ]; then
    install -m 0600 "$ICI/sauvegarde.conf.example" /etc/cocooning/sauvegarde.conf
fi
systemctl daemon-reload
if grep -q '^DESTINATAIRE_AGE="age1' /etc/cocooning/sauvegarde.conf; then
    systemctl enable --now cocooning-sauvegarde.timer >/dev/null 2>&1
    echo "Sauvegarde quotidienne active."
else
    echo "Sauvegarde pas encore activée : lancer cocooning-creer-cle-sauvegarde (voir le guide)."
fi

etape "Pare-feu du conteneur"
if [ -z "${IP_NPM:-}" ]; then
    echo "IP_NPM vide dans lxc.conf : pas de pare-feu, le serveur est joignable par tout le réseau local."
else
    sed "s|__IP_NPM__|$IP_NPM|g" "$ICI/pare-feu.nft" > /etc/nftables.conf.nouveau
    if nft -c -f /etc/nftables.conf.nouveau; then
        mv /etc/nftables.conf.nouveau /etc/nftables.conf
        systemctl enable nftables >/dev/null 2>&1
        if systemctl restart nftables; then
            echo "Ports 8080 et 2586 ouverts à $IP_NPM seulement."
        else
            echo "ATTENTION : le pare-feu n'a pas pu démarrer (journalctl -u nftables). Le serveur marche sans."
        fi
    else
        rm -f /etc/nftables.conf.nouveau
        echo "ATTENTION : règles de pare-feu refusées, pare-feu non activé."
    fi
fi

rm -f "$ICI/cocooning-serveur.tar"
echo
echo "Installation terminée."
