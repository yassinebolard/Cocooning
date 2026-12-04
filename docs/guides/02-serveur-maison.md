# 2a. Installer le serveur à la maison

Vous avez un ordinateur qui peut rester allumé jour et nuit ? Il peut héberger Cocooning, sans abonnement. Deux façons de faire :

| | Pour qui | Guide |
|---|---|---|
| **A. Mini-PC sous Debian** | Un petit ordinateur dédié (Lenovo Tiny, Intel NUC, vieux portable...) | Ci-dessous |
| **B. Proxmox** | Vous avez déjà un serveur Proxmox avec Nginx Proxy Manager et Cloudflare | [deploiement-proxmox.md](../deploiement-proxmox.md) |

> **Bon à savoir** : à la maison, le serveur dépend de votre box et de votre électricité. Une coupure de courant ou de fibre coupe Cocooning (sauf le SMS de secours du S.O.S). Si cela vous inquiète, préférez un [serveur loué](03-serveur-ovh.md).

## A. Mini-PC sous Debian

**Durée** : 45 minutes. **Il faut** : un mini-PC avec 2 Go de mémoire ou plus, une clé USB de 4 Go, un nom de domaine (environ 10 € par an), l'accès à l'interface de votre box.

### Étape 1. Installer Debian sur le mini-PC

1. Téléchargez Debian sur [debian.org](https://www.debian.org/download) (l'image « netinst »).
2. Copiez-la sur la clé USB avec [Balena Etcher](https://etcher.balena.io/) ou [Rufus](https://rufus.ie/).
3. Démarrez le mini-PC sur la clé (touche F12, F2 ou Échap au démarrage selon la marque) et suivez l'installation :
   - au choix des logiciels, cochez seulement **serveur SSH** et **utilitaires usuels du système** (pas d'environnement de bureau) ;
   - notez le mot de passe du compte `root`.
4. Une fois Debian installé, connectez-vous et tapez `ip -br a` : notez l'adresse qui commence par `192.168.` (par exemple `192.168.1.20`).

### Étape 2. Donner une adresse fixe au mini-PC

Dans l'interface de votre box (souvent `http://192.168.1.1`), cherchez **DHCP** ou **Baux statiques** et réservez l'adresse du mini-PC. Ainsi elle ne changera plus.

### Étape 3. Ouvrir la porte de la box

Toujours dans la box, rubrique **NAT**, **Redirection de ports** ou **Pare-feu** :

| Port externe | Vers | Port interne |
|---|---|---|
| 80 (TCP) | l'adresse du mini-PC | 80 |
| 443 (TCP) | l'adresse du mini-PC | 443 |

Notez aussi l'**adresse IP publique** de la box (affichée sur sa page d'accueil, ou sur [ifconfig.me](https://ifconfig.me)).

> Si votre box change d'adresse publique de temps en temps (fréquent chez certains fournisseurs), activez son option **DynDNS**, ou demandez une IP fixe à votre fournisseur (souvent gratuit en fibre). Sinon le serveur devient injoignable au prochain changement.

### Étape 4. Le nom de domaine

Chez votre fournisseur de domaine, dans la **zone DNS**, ajoutez deux entrées de type **A** :

| Sous-domaine | Cible |
|---|---|
| `cocooning` | l'adresse IP publique de la box |
| `ntfy` | la même adresse |

### Étape 5. Installer Cocooning

Depuis votre ordinateur, ouvrez un terminal (Windows : PowerShell) et connectez-vous au mini-PC :

```bash
ssh votre-utilisateur@192.168.1.20
```

```bash
su -
```

(tapez le mot de passe `root`). Puis suivez exactement les **étapes 4 à 9 du [guide du serveur loué](03-serveur-ovh.md#étape-4-télécharger-cocooning)** : téléchargement, réglages, `bash debian/installer.sh`, vérification et sauvegarde. Le script est le même.

À la vérification, testez bien depuis le téléphone **en 4G** : en Wi-Fi à la maison, certaines box ne savent pas « faire demi-tour » vers le mini-PC.

## B. Proxmox (utilisateurs avancés)

Le guide [deploiement-proxmox.md](../deploiement-proxmox.md) crée un conteneur LXC dédié, derrière Nginx Proxy Manager et Cloudflare, avec des sauvegardes Proxmox. Les paquets de serveur sont les mêmes (`cocooning-deploiement.tar` des [Releases](https://github.com/yassinebolard/Cocooning/releases)) : vous pouvez sauter son étape 2 (fabrication du paquet sur le PC) et télécharger le paquet directement sur le Proxmox :

```bash
cd /root && curl -fLO https://github.com/yassinebolard/Cocooning/releases/latest/download/cocooning-deploiement.tar
```

Suite : [choisir les notifications](04-notifications.md).
