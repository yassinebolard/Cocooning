# Mettre à jour et sauvegarder

## Être prévenu des nouvelles versions

Sur [la page du projet](https://github.com/yassinebolard/Cocooning), bouton **Watch**, **Custom**, cochez **Releases**. GitHub vous écrit à chaque nouvelle version. Les nouveautés sont listées dans [CHANGELOG.md](../../CHANGELOG.md).

Les numéros de version suivent la forme **1.Y.Z** : `Y` change avec une nouvelle série de fonctions, `Z` avec des corrections. Mettez à jour **le serveur d'abord, puis l'appli** sur les deux téléphones.

## Mettre à jour le serveur

**Sur le serveur** (`ssh`, puis `sudo -i`) :

```bash
cd /root && rm -rf cocooning-deploiement cocooning-deploiement.tar && curl -fLO https://github.com/yassinebolard/Cocooning/releases/latest/download/cocooning-deploiement.tar
```

```bash
tar -xf cocooning-deploiement.tar && cd cocooning-deploiement && bash debian/installer.sh
```

Vos réglages (gardés dans `/etc/cocooning/`) et vos données (`/var/lib/cocooning/`) ne bougent pas. L'ancienne version du programme reste dans `/opt/cocooning.precedent`. Pour y revenir :

```bash
systemctl stop cocooning && mv /opt/cocooning /opt/cocooning.casse && mv /opt/cocooning.precedent /opt/cocooning && systemctl start cocooning
```

Sur un Proxmox : [deploiement-proxmox.md](../deploiement-proxmox.md), étape 11.

## Mettre à jour l'appli

Onglet **Actions** de votre dépôt privé, **Fabriquer mon appli**, **Run workflow**. Installez le nouvel APK par-dessus l'ancien sur les deux téléphones ([guide 5](06-installer-android.md#mettre-à-jour-lappli)).

## Les sauvegardes

Trois protections complémentaires :

| Quoi | Où | Comment |
|---|---|---|
| **Vos données, téléphone par téléphone** | Sur le serveur, chiffrées par votre phrase de récupération | Dans l'appli : **Réglages, Sauvegarde**. Automatique une fois créée. |
| **La base du serveur** | Sur le serveur, chiffrée chaque nuit à 3 h 30 | `cocooning-creer-cle-sauvegarde`, une fois (voir plus bas). |
| **Tout le serveur** | Chez l'hébergeur ou sur votre Proxmox | Option de sauvegarde du VPS, ou sauvegarde Proxmox du conteneur. |

### Activer l'export chiffré du serveur

```bash
cocooning-creer-cle-sauvegarde
```

La clé privée `AGE-SECRET-KEY-...` s'affiche **une seule fois** : rangez-la dans un gestionnaire de mots de passe avant de taper `oui`. Elle n'est jamais gardée sur le serveur, ce qui veut dire que même quelqu'un qui volerait le serveur ne pourrait pas lire les sauvegardes.

Les fichiers arrivent dans `/var/lib/cocooning/sauvegardes`. Réglages (dossier, durée de conservation, médias inclus ou non) : `/etc/cocooning/sauvegarde.conf`.

Pour en garder une copie chez vous, **sur votre ordinateur** :

```bash
scp debian@51.75.12.34:/var/lib/cocooning/sauvegardes/cocooning-AAAA-MM-JJ-0330.tar.age .
```

(le dossier n'est lisible qu'en administrateur : copiez d'abord le fichier dans `/tmp` avec `sudo cp`, ou utilisez le compte `root`.)

### Restaurer le serveur

Copiez l'archive sur le serveur, puis :

```bash
cocooning-restaurer /root/cocooning-AAAA-MM-JJ-0330.tar.age
```

Le script demande la clé privée, montre ce qu'il a trouvé, demande confirmation, garde l'ancienne base de côté et redémarre le serveur.

### Changer de téléphone

Dans l'appli, **Réglages, Nouveau téléphone** : l'ancien téléphone affiche un code QR que le nouveau scanne. Sans l'ancien téléphone, installez l'appli sur le nouveau et choisissez **restaurer** avec votre phrase de récupération. L'historique revient ; le code de sécurité de la messagerie change (c'est normal, comparez-le de nouveau).
