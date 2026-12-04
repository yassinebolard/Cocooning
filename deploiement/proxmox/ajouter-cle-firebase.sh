#!/usr/bin/env bash
# Pose la clé du compte de service Firebase dans le conteneur et la déclare dans
# /etc/cocooning/server.conf (reveil.fcm.compteService), puis redémarre le serveur.
#   bash proxmox/ajouter-cle-firebase.sh /root/firebase-compte-service.json
# La clé n'est jamais dans le dépôt ni dans le paquet : elle est copiée à part depuis le PC.
set -euo pipefail
# shellcheck source=commun.sh
source "$(dirname "$0")/commun.sh"

SOURCE="${1:-}"
[ -n "$SOURCE" ] && [ -f "$SOURCE" ] || erreur "donner le chemin du fichier JSON, par exemple : bash proxmox/ajouter-cle-firebase.sh /root/firebase-compte-service.json"
grep -q '"type": *"service_account"' "$SOURCE" || erreur "$SOURCE n'est pas une clé de compte de service Firebase."

CLE=/etc/cocooning/firebase-compte-service.json
CONF=/etc/cocooning/server.conf

etape "Copie de la clé dans le conteneur $CTID"
pct push "$CTID" "$SOURCE" "$CLE"
pct exec "$CTID" -- chown root:cocooning "$CLE"
pct exec "$CTID" -- chmod 0640 "$CLE"

etape "Déclaration dans $CONF"
pct exec "$CTID" -- sed -i "s|^      compteService = \"\"\$|      compteService = \"$CLE\"|" "$CONF"
pct exec "$CTID" -- grep -q "compteService = \"$CLE\"" "$CONF" \
    || erreur "la ligne compteService n'a pas pu être modifiée : l'écrire à la main dans $CONF (pct enter $CTID puis nano $CONF)."

etape "Redémarrage du serveur"
pct exec "$CTID" -- systemctl restart cocooning
attendre_sante || erreur "le serveur ne redémarre pas. Voir : pct exec $CTID -- journalctl -u cocooning -n 50"
echo "Clé Firebase en place, le serveur répond."
echo "Effacer maintenant la copie sur l'hôte : shred -u $SOURCE"
