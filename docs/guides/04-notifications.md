# 3. Choisir les notifications : Firebase ou ntfy

Quand l'appli est fermée, il faut **réveiller** le téléphone à l'arrivée d'un message ou d'une alerte S.O.S. Ce réveil ne contient rien : ni texte, ni nom. Le téléphone se réveille, va chercher le message chiffré sur votre serveur, et l'affiche.

| | Firebase (Google) | ntfy (sans Google) |
|---|---|---|
| Pour quels téléphones | Ceux qui ont le Play Store (Samsung, Oppo, Xiaomi, Pixel...) | Tous, y compris sans services Google (/e/OS, GrapheneOS...) |
| Fiabilité | Excellente, même en économie de batterie | Très bonne, l'appli garde une connexion ouverte |
| Batterie | Rien de plus | Un peu plus |
| Installation | Créer un projet Firebase (10 minutes) | Déjà fait par le script du serveur si `DOMAINE_NTFY` est rempli |
| Ce que voit Google | Qu'un réveil vide part vers un téléphone | Rien |

**Notre conseil** : mettez les deux. L'appli utilise Firebase quand il est là, et ntfy sinon. Si vous voulez rester sans Google, ntfy seul suffit. Sans aucun des deux, les messages arrivent seulement toutes les 15 minutes.

## Option A. ntfy

Rien à faire si vous avez rempli `DOMAINE_NTFY` à l'installation du serveur : notez simplement l'adresse `https://ntfy.votre-domaine.fr`. Elle sert à [fabriquer l'appli](05-fabriquer-appli.md) (réglage `reveil.ntfy.adresse`).

Vérifiez : dans le navigateur, `https://ntfy.votre-domaine.fr/v1/health` affiche `{"healthy":true}`.

## Option B. Firebase Cloud Messaging

Il faut deux choses : **une clé côté serveur** (pour envoyer les réveils) et **quatre identifiants côté appli** (pour les recevoir).

### 1. Créer le projet

1. Allez sur [console.firebase.google.com](https://console.firebase.google.com) avec un compte Google.
2. **Créer un projet**, nom `cocooning` (ou ce que vous voulez). Google Analytics : **désactivé**.

### 2. Déclarer l'appli Android

1. Sur la page du projet, cliquez sur l'icône **Android**.
2. **Nom du package Android** : `fr.agdc.cocooning` (exactement).
3. Pseudo : `Cocooning`. Ignorez le certificat SHA-1. **Enregistrer l'application**.
4. Firebase propose de télécharger `google-services.json` : **téléchargez-le** mais **ne le mettez jamais sur GitHub**. Ouvrez-le avec le Bloc-notes et relevez :

| Dans `google-services.json` | Réglage Cocooning |
|---|---|
| `"current_key"` (commence par `AIza`) | `firebase.cleApi` |
| `"mobilesdk_app_id"` (comme `1:1234:android:abcd`) | `firebase.idAppli` |
| `"project_id"` | `firebase.idProjet` |
| `"project_number"` | `firebase.idExpediteur` |

Ces quatre valeurs servent à [fabriquer l'appli](05-fabriquer-appli.md). Ensuite, vous pouvez effacer le fichier.

> La clé `AIza...` finit dans l'appli et n'est pas un vrai secret. Par prudence, dans la [console Google Cloud](https://console.cloud.google.com/apis/credentials) du projet, limitez-la à l'appli Android `fr.agdc.cocooning`.

### 3. La clé du serveur

1. Dans Firebase : roue dentée, **Paramètres du projet**, onglet **Comptes de service**.
2. **Générer une nouvelle clé privée**. Un fichier `.json` est téléchargé. **C'est un vrai secret** : ne le partagez avec personne, ne le mettez jamais sur GitHub.
3. Envoyez-le sur votre serveur. Depuis votre ordinateur (PowerShell, dans le dossier Téléchargements, nom du fichier à adapter) :

```bash
scp cocooning-firebase-adminsdk-xxxxx.json debian@51.75.12.34:/tmp/firebase.json
```

4. **Sur le serveur** (`ssh`, puis `sudo -i`) :

```bash
install -o root -g cocooning -m 0640 /tmp/firebase.json /etc/cocooning/firebase-compte-service.json && shred -u /tmp/firebase.json
```

```bash
sed -i 's|^      compteService = ""$|      compteService = "/etc/cocooning/firebase-compte-service.json"|' /etc/cocooning/server.conf && systemctl restart cocooning
```

5. Vérifiez : `journalctl -u cocooning -n 20 --no-pager` ne doit pas montrer d'erreur Firebase.

Sur un Proxmox, le script `proxmox/ajouter-cle-firebase.sh` fait les étapes 3 et 4 pour vous (voir [deploiement-proxmox.md](../deploiement-proxmox.md)).

## Réglages côté téléphone

Quel que soit votre choix, certaines marques coupent les applis en arrière-plan pour gagner de la batterie. Au premier lancement, Cocooning vous guide vers les bons réglages (Samsung, Oppo, Xiaomi...). Suivez-les : c'est ce qui garantit qu'une alerte S.O.S sonne à temps.

Suite : [fabriquer votre appli](05-fabriquer-appli.md).
