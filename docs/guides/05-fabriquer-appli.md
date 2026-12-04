# 4. Fabriquer votre appli, branchée sur votre serveur

L'appli Cocooning doit connaître l'adresse de **votre** serveur et vos réglages de notifications. Ils sont écrits dedans au moment de la fabrication : c'est pour ça qu'il n'y a pas d'appli toute faite à télécharger. Bonne nouvelle : GitHub peut la fabriquer pour vous, gratuitement, sans rien installer.

Tous les réglages de l'appli tiennent dans **un seul fichier**, `config/cocooning.properties` (modèle commenté : [`config/cocooning.properties.example`](../../config/cocooning.properties.example)). Avec la méthode A, ce sont des « secrets » GitHub qui le remplissent pour vous.

| Réglage | Ce qu'on y met | Obligatoire |
|---|---|---|
| `serveur.adresse` | `https://cocooning.votre-domaine.fr` | Oui |
| `reveil.ntfy.adresse` | `https://ntfy.votre-domaine.fr` | Si vous utilisez ntfy |
| `firebase.cleApi`, `firebase.idAppli`, `firebase.idProjet`, `firebase.idExpediteur` | Les 4 valeurs du [guide des notifications](04-notifications.md#2-déclarer-lappli-android) | Si vous utilisez Firebase |

## Méthode A. Avec GitHub, sans rien installer (recommandée)

**Durée** : 20 minutes la première fois, puis 2 clics à chaque mise à jour.

### Étape 1. Créer votre copie privée

1. Créez un compte gratuit sur [github.com](https://github.com/signup) si vous n'en avez pas.
2. Ouvrez la page de Cocooning : [github.com/yassinebolard/Cocooning](https://github.com/yassinebolard/Cocooning).
3. Cliquez sur le bouton vert **Use this template**, puis **Create a new repository**.
4. Nom : `mon-cocooning`. Cochez bien **Private**. Puis **Create repository**.

> **Pourquoi privé ?** Vos réglages et votre appli y seront rangés. Les fabrications refusent de tourner dans un dépôt public, pour vous protéger.

### Étape 2. Créer votre clé de signature (une seule fois)

La clé de signature prouve à vos téléphones que chaque mise à jour vient bien de vous.

1. Dans votre dépôt `mon-cocooning`, onglet **Actions**. Si GitHub le demande, cliquez sur **I understand my workflows, go ahead and enable them**.
2. À gauche, **Créer ma clé de signature**, puis à droite **Run workflow**, puis le bouton vert **Run workflow**.
3. Attendez la coche verte (une minute), cliquez sur la ligne, et en bas de la page, section **Artifacts**, téléchargez **ma-cle-de-signature**.
4. Ouvrez le fichier `.zip` : il contient `SIGNATURE_CLE_BASE64.txt`, `SIGNATURE_MOT_DE_PASSE.txt` et `cle-signature.p12`.

> ⚠️ **Gardez ce dossier précieusement** (gestionnaire de mots de passe, clé USB rangée). Si vous perdez la clé, une mise à jour de l'appli obligera à la désinstaller, et donc à restaurer votre sauvegarde. Ne la partagez avec personne.

### Étape 3. Entrer vos réglages

Dans votre dépôt : **Settings**, puis à gauche **Secrets and variables**, **Actions**, et **New repository secret** pour chaque ligne :

| Nom du secret (exactement) | Valeur |
|---|---|
| `COCOONING_SERVEUR` | `https://cocooning.votre-domaine.fr` |
| `SIGNATURE_CLE_BASE64` | tout le contenu de `SIGNATURE_CLE_BASE64.txt` (une très longue ligne) |
| `SIGNATURE_MOT_DE_PASSE` | le contenu de `SIGNATURE_MOT_DE_PASSE.txt` |
| `COCOONING_NTFY` | `https://ntfy.votre-domaine.fr` (si ntfy) |
| `FIREBASE_CLE_API` | la valeur `AIza...` (si Firebase) |
| `FIREBASE_ID_APPLI` | la valeur `1:...:android:...` (si Firebase) |
| `FIREBASE_ID_PROJET` | l'identifiant du projet (si Firebase) |
| `FIREBASE_ID_EXPEDITEUR` | le numéro du projet (si Firebase) |

Un secret ne se relit jamais, même par vous : c'est normal. Pour le corriger, cliquez dessus et remplacez sa valeur.

### Étape 4. Fabriquer l'appli

1. Onglet **Actions**, à gauche **Fabriquer mon appli**, **Run workflow**. Laissez « Version » vide pour avoir la dernière, puis **Run workflow**.
2. Patientez 15 à 25 minutes (la première fois est la plus longue).
3. Coche verte : cliquez sur la ligne, section **Artifacts**, téléchargez **cocooning-1.0.0** (le numéro suit la version). Le `.zip` contient `cocooning-1.0.0.apk` : votre appli !

La fabrication part toujours du code officiel de Cocooning, à la version publiée choisie. Votre copie ne sert qu'à garder vos secrets.

Une croix rouge ? Cliquez sur la ligne puis sur l'étape en rouge : le message dit quoi corriger (le plus souvent un secret manquant ou mal copié).

Suite : [installer l'appli sur Android](06-installer-android.md).

## Méthode B. Sur votre ordinateur, avec Android Studio

Pour les curieux et les développeurs. **Il faut** : [Android Studio](https://developer.android.com/studio) et [Git](https://git-scm.com/downloads).

1. Récupérez le code :

```bash
git clone https://github.com/yassinebolard/Cocooning.git
```

2. Dans le dossier `Cocooning/config`, copiez `cocooning.properties.example` en `cocooning.properties`, ouvrez-le avec un éditeur de texte et remplissez vos valeurs (tableau en haut de ce guide). Ce fichier n'est jamais envoyé sur GitHub (il est ignoré par Git).
3. Pour signer, copiez `signature.properties.example` en `signature.properties` et suivez les explications qu'il contient (création de la clé avec `keytool`). Sans lui, l'appli est signée avec une clé de test, ce qui ne convient pas pour un usage durable.
4. Ouvrez le dossier `Cocooning` dans Android Studio et laissez-le se préparer (barre de progression en bas, plusieurs minutes la première fois).
5. Dans le terminal d'Android Studio (en bas) :

```bash
./gradlew :app:assembleRelease
```

(sous Windows : `.\gradlew :app:assembleRelease`). L'appli est dans `app/build/outputs/apk/release/app-release.apk`.

Après une modification de `cocooning.properties`, refabriquez l'appli : les réglages sont lus à la fabrication.
