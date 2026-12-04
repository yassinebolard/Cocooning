#!/usr/bin/env bash
# Crée le conteneur LXC Cocooning (Debian 13, non privilégié, sans Docker) puis y installe le
# serveur. À lancer UNE fois, dans le Shell de l'hôte Proxmox :
#   bash proxmox/creer-conteneur.sh
# Réglages : lxc.conf (cahier des charges section 9.3 : 1 vCPU, 1 Go de RAM, 60 Go de données).
set -euo pipefail
# shellcheck source=commun.sh
source "$(dirname "$0")/commun.sh"

if pct status "$CTID" >/dev/null 2>&1; then
    erreur "le conteneur $CTID existe déjà. Pour mettre à jour le serveur : bash proxmox/deployer.sh"
fi
pvesm status | awk 'NR>1 {print $1}' | grep -qx "$STOCKAGE" || erreur "stockage « $STOCKAGE » inconnu (voir pvesm status)."
ip link show "$PONT" >/dev/null 2>&1 || erreur "pont réseau « $PONT » inconnu (voir ip -br link)."

etape "Modèle Debian 13"
pveam update >/dev/null
# Le modèle de l'architecture de l'hôte : pveam propose aussi des modèles arm64, qu'un hôte
# amd64 ne sait pas démarrer.
ARCH="$(dpkg --print-architecture)"
MODELE="$(pveam available --section system | awk -v arch="$ARCH" '$2 ~ "^debian-13-standard_.*_" arch "[.]tar" {print $2}' | sort -V | tail -n 1)"
[ -n "$MODELE" ] || erreur "aucun modèle debian-13-standard pour $ARCH proposé par pveam available."
if pveam list "$STOCKAGE_MODELES" | grep -q "$MODELE"; then
    echo "Déjà téléchargé : $MODELE"
else
    pveam download "$STOCKAGE_MODELES" "$MODELE"
fi

etape "Création du conteneur $CTID ($NOM)"
# nesting=1 : systemd de Debian 13 en a besoin pour isoler ses services (et le nôtre).
# mp0 : disque des données, monté sur /var/lib/cocooning, inclus dans les sauvegardes Proxmox.
pct create "$CTID" "$STOCKAGE_MODELES:vztmpl/$MODELE" \
    --hostname "$NOM" \
    --unprivileged 1 \
    --features nesting=1 \
    --cores 1 \
    --memory 1024 \
    --swap 512 \
    --rootfs "$STOCKAGE:$TAILLE_RACINE" \
    --mp0 "$STOCKAGE:$TAILLE_DONNEES,mp=/var/lib/cocooning,backup=1" \
    --net0 "name=eth0,bridge=$PONT,ip=$IP,gw=$PASSERELLE,firewall=1" \
    --timezone "$FUSEAU" \
    --onboot 1 \
    --description "Serveur Cocooning (Ktor) et ntfy. Installé par deploiement/proxmox/creer-conteneur.sh"

etape "Démarrage"
pct start "$CTID"
for i in $(seq 1 30); do
    if pct exec "$CTID" -- getent hosts deb.debian.org >/dev/null 2>&1; then break; fi
    [ "$i" -eq 30 ] && erreur "le conteneur n'a pas accès à Internet. Vérifier IP et PASSERELLE dans lxc.conf."
    sleep 2
done
echo "Le conteneur est démarré et joint Internet."

bash "$RACINE/proxmox/deployer.sh"
