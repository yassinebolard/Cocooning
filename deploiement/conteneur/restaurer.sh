#!/usr/bin/env bash
# Remet en place une sauvegarde chiffrée : base SQLite, comptes ntfy, et les médias s'ils y sont.
#   cocooning-restaurer /root/cocooning-AAAA-MM-JJ-HHMM.tar.age
# La clé privée age (AGE-SECRET-KEY-...) est demandée à l'écran. La configuration contenue dans
# la sauvegarde est extraite dans /root/restauration/config pour comparaison, sans remplacer
# celle en place.
set -euo pipefail
ARCHIVE="${1:-}"
DONNEES=/var/lib/cocooning
if [ -z "$ARCHIVE" ] || [ ! -f "$ARCHIVE" ]; then
    echo "Usage : cocooning-restaurer fichier.tar.age"
    exit 1
fi

read -r -s -p "Coller la clé privée AGE-SECRET-KEY-... puis Entrée : " CLE
echo
DOSSIER_CLE="$(mktemp -d)"
trap 'shred -u "$DOSSIER_CLE/cle.txt" 2>/dev/null; rm -rf "$DOSSIER_CLE"' EXIT
printf '%s\n' "$CLE" > "$DOSSIER_CLE/cle.txt"

rm -rf /root/restauration
install -d -m 0700 /root/restauration
age -d -i "$DOSSIER_CLE/cle.txt" "$ARCHIVE" | tar -xf - -C /root/restauration
if [ ! -f /root/restauration/cocooning/cocooning.db ]; then
    echo "Archive sans base : rien n'est changé."
    exit 1
fi

read -r -p "Remplacer la base actuelle du serveur par celle de la sauvegarde ? (oui/non) " reponse
if [ "$reponse" != "oui" ]; then
    echo "Rien n'est changé. Contenu extrait dans /root/restauration."
    exit 0
fi

systemctl stop cocooning
systemctl stop ntfy 2>/dev/null || true
AVANT="$DONNEES/avant-restauration-$(date +%Y%m%d-%H%M%S)"
install -d -o cocooning -g cocooning -m 0700 "$AVANT"
mv "$DONNEES"/cocooning.db* "$AVANT"/ 2>/dev/null || true
install -o cocooning -g cocooning -m 0640 /root/restauration/cocooning/cocooning.db "$DONNEES/cocooning.db"
if [ -d /root/restauration/medias ]; then
    mv "$DONNEES/medias" "$AVANT/medias"
    mv /root/restauration/medias "$DONNEES/medias"
    chown -R cocooning:cocooning "$DONNEES/medias"
fi
if [ -f /root/restauration/ntfy/user.db ] && [ -d /var/lib/ntfy ]; then
    mv /var/lib/ntfy/user.db "$AVANT/ntfy-user.db" 2>/dev/null || true
    rm -f /var/lib/ntfy/user.db-wal /var/lib/ntfy/user.db-shm
    install -o ntfy -g ntfy -m 0640 /root/restauration/ntfy/user.db /var/lib/ntfy/user.db
fi
systemctl start ntfy 2>/dev/null || true
systemctl start cocooning
echo "Restauration faite. Ancienne base gardée dans $AVANT (à effacer quand tout va bien)."
echo "Configuration de la sauvegarde (non appliquée) : /root/restauration/config"
