#!/usr/bin/env bash
# Crée la paire de clés age des sauvegardes : la clé publique va dans
# /etc/cocooning/sauvegarde.conf, la clé privée est affichée UNE fois puis effacée du serveur.
# À lancer une fois, dans le conteneur : cocooning-creer-cle-sauvegarde
set -euo pipefail
CONF_SAUVEGARDE=/etc/cocooning/sauvegarde.conf

if grep -q '^DESTINATAIRE_AGE="age1' "$CONF_SAUVEGARDE"; then
    echo "Une clé est déjà déclarée dans $CONF_SAUVEGARDE."
    read -r -p "La remplacer ? Les anciennes sauvegardes resteront lisibles avec l'ancienne clé privée. (oui/non) " reponse
    [ "$reponse" = "oui" ] || exit 0
fi

DOSSIER_CLE="$(mktemp -d)"
PRIVEE="$DOSSIER_CLE/cle.txt"
trap 'shred -u "$PRIVEE" 2>/dev/null; rm -rf "$DOSSIER_CLE"' EXIT
age-keygen -o "$PRIVEE" 2>/dev/null
PUBLIQUE="$(age-keygen -y "$PRIVEE")"
sed -i "s|^DESTINATAIRE_AGE=.*|DESTINATAIRE_AGE=\"$PUBLIQUE\"|" "$CONF_SAUVEGARDE"

echo
echo "================================================================================"
echo " CLÉ PRIVÉE DES SAUVEGARDES : à copier MAINTENANT dans un gestionnaire de mots de"
echo " passe (ou sur papier). Elle ne sera plus jamais affichée et n'est gardée nulle"
echo " part sur le serveur. Sans elle, aucune sauvegarde ne peut être relue."
echo "================================================================================"
echo
grep '^AGE-SECRET-KEY-' "$PRIVEE"
echo
echo "================================================================================"
reponse=""
while [ "$reponse" != "oui" ]; do
    read -r -p "Taper oui une fois la clé privée copiée en lieu sûr : " reponse
done
clear

systemctl enable --now cocooning-sauvegarde.timer >/dev/null 2>&1
echo "Clé publique écrite dans $CONF_SAUVEGARDE ; sauvegarde quotidienne activée (3 h 30)."
echo "Premier essai : systemctl start cocooning-sauvegarde && journalctl -u cocooning-sauvegarde -n 5"
