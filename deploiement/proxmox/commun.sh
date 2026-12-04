# Fonctions communes aux scripts lancés sur l'hôte Proxmox. Lu par « source », pas lancé seul.

etape() { printf '\n\033[1m==> %s\033[0m\n' "$*"; }
erreur() { printf '\n\033[31mERREUR : %s\033[0m\n' "$*" >&2; exit 1; }

# Dossier du paquet de déploiement (celui qui contient lxc.conf).
RACINE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

command -v pct >/dev/null 2>&1 || erreur "à lancer dans le Shell de l'hôte Proxmox, pas dans un conteneur."
[ "$(id -u)" -eq 0 ] || erreur "à lancer en root."
[ -f "$RACINE/lxc.conf" ] || erreur "$RACINE/lxc.conf manque. Faire : cp $RACINE/lxc.conf.example $RACINE/lxc.conf puis nano $RACINE/lxc.conf"

# Un fichier modifié sous Windows peut avoir des fins de ligne CRLF : on les retire.
sed -i 's/\r$//' "$RACINE/lxc.conf"
# shellcheck source=/dev/null
source "$RACINE/lxc.conf"

# Attend que le serveur Cocooning réponde dans le conteneur (60 s au plus).
attendre_sante() {
    local i
    for i in $(seq 1 30); do
        if pct exec "$CTID" -- curl -fsS --max-time 2 http://127.0.0.1:8080/sante >/dev/null 2>&1; then
            return 0
        fi
        sleep 2
    done
    return 1
}
