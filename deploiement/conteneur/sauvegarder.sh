#!/usr/bin/env bash
# Export chiffré du serveur Cocooning : copie à chaud de la base SQLite, comptes ntfy,
# configuration et clé Firebase (et les médias si INCLURE_MEDIAS=oui), le tout dans une archive
# chiffrée par age pour la clé publique de /etc/cocooning/sauvegarde.conf.
# Lancé chaque nuit par cocooning-sauvegarde.timer ; à la main : systemctl start cocooning-sauvegarde
set -euo pipefail

CONF_SAUVEGARDE=/etc/cocooning/sauvegarde.conf
DONNEES=/var/lib/cocooning
erreur() { echo "ERREUR : $*" >&2; exit 1; }

[ -f "$CONF_SAUVEGARDE" ] || erreur "$CONF_SAUVEGARDE manque."
# shellcheck source=/dev/null
source "$CONF_SAUVEGARDE"
[[ "${DESTINATAIRE_AGE:-}" == age1* ]] || erreur "DESTINATAIRE_AGE vide : lancer cocooning-creer-cle-sauvegarde."
install -d -m 0700 "$DOSSIER"

TRAVAIL="$(mktemp -d "$DONNEES/.sauvegarde.XXXXXX")"
trap 'rm -rf "$TRAVAIL"' EXIT
chmod 0711 "$TRAVAIL"

# Copie à chaud par l'API de sauvegarde de SQLite, sous le compte propriétaire de chaque base,
# pour ne jamais laisser de fichier -wal ou -shm appartenant à root.
install -d -o cocooning -g cocooning -m 0700 "$TRAVAIL/cocooning"
runuser -u cocooning -- sqlite3 "$DONNEES/cocooning.db" ".backup '$TRAVAIL/cocooning/cocooning.db'"
[ "$(runuser -u cocooning -- sqlite3 "$TRAVAIL/cocooning/cocooning.db" 'PRAGMA integrity_check')" = "ok" ] \
    || erreur "la copie de la base est abîmée."
if [ -f /var/lib/ntfy/user.db ]; then
    install -d -o ntfy -g ntfy -m 0700 "$TRAVAIL/ntfy"
    runuser -u ntfy -- sqlite3 /var/lib/ntfy/user.db ".backup '$TRAVAIL/ntfy/user.db'"
fi
install -d -m 0700 "$TRAVAIL/config"
cp -a /etc/cocooning/. "$TRAVAIL/config/"
if [ -f /etc/ntfy/server.yml ]; then
    cp -a /etc/ntfy/server.yml "$TRAVAIL/config/ntfy-server.yml"
fi

NOM="cocooning-$(date +%Y-%m-%d-%H%M).tar.age"
ELEMENTS=(-C "$TRAVAIL" cocooning config)
if [ -d "$TRAVAIL/ntfy" ]; then
    ELEMENTS+=(ntfy)
fi
if [ "${INCLURE_MEDIAS:-non}" = "oui" ]; then
    ELEMENTS+=(-C "$DONNEES" medias)
fi
tar -cf - "${ELEMENTS[@]}" | age -r "$DESTINATAIRE_AGE" -o "$DOSSIER/$NOM.partiel"
mv "$DOSSIER/$NOM.partiel" "$DOSSIER/$NOM"
chmod 0600 "$DOSSIER/$NOM"

find "$DOSSIER" -maxdepth 1 -name 'cocooning-*.tar.age' -mtime +"${CONSERVATION_JOURS:-14}" -delete
find "$DOSSIER" -maxdepth 1 -name '*.partiel' -mtime +1 -delete
echo "Sauvegarde écrite : $DOSSIER/$NOM ($(du -h "$DOSSIER/$NOM" | cut -f1))"
