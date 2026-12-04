#!/usr/bin/env bash
# Installe ou met à jour le serveur Cocooning (et ntfy) dans le conteneur existant.
# À relancer après chaque nouveau paquet copié sur le Proxmox :
#   bash proxmox/deployer.sh
# La configuration déjà en place (/etc/cocooning/server.conf) et les données sont gardées.
set -euo pipefail
# shellcheck source=commun.sh
source "$(dirname "$0")/commun.sh"

pct status "$CTID" >/dev/null 2>&1 || erreur "le conteneur $CTID n'existe pas. Le créer : bash proxmox/creer-conteneur.sh"
[ -f "$RACINE/cocooning-serveur.tar" ] || erreur "$RACINE/cocooning-serveur.tar manque : refaire le paquet sur le PC."
pct status "$CTID" | grep -q running || pct start "$CTID"

etape "Copie des fichiers dans le conteneur $CTID"
CIBLE=/root/installation
pct exec "$CTID" -- rm -rf "$CIBLE"
pct exec "$CTID" -- install -d -m 0700 "$CIBLE"
for fichier in "$RACINE"/conteneur/* "$RACINE/lxc.conf" "$RACINE/server.conf.example" "$RACINE/cocooning-serveur.tar"; do
    pct push "$CTID" "$fichier" "$CIBLE/$(basename "$fichier")"
done

pct exec "$CTID" -- bash "$CIBLE/installer.sh"
if [ -n "${DOMAINE_NTFY:-}" ]; then
    pct exec "$CTID" -- bash "$CIBLE/installer-ntfy.sh"
fi

etape "Vérification"
attendre_sante || erreur "le serveur ne répond pas. Voir : pct exec $CTID -- journalctl -u cocooning -n 50"
echo "Le serveur Cocooning répond dans le conteneur $CTID."
echo "Suite du guide : clé Firebase, puis Cloudflare et Nginx Proxy Manager."
