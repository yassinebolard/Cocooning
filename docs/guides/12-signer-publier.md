# Signer et publier une version (mainteneurs)

Ce guide sert à la personne qui publie Cocooning. Pour installer Cocooning chez vous, suivez plutôt le [guide 4](05-fabriquer-appli.md).

## Les numéros de version

Forme **X.Y.Z** :

| Chiffre | Sens |
|---|---|
| **X** | `1` pour la version publique (ce dépôt). Le dépôt de développement privé utilise `0`. |
| **Y** | La version du cahier des charges de l'appli : une nouvelle série de fonctions. |
| **Z** | Le correctif : corrections et petits ajouts dans une même série. |

Le numéro est dans le fichier `VERSION` et dans `app/build.gradle.kts` (`versionName`). `versionCode` vaut `10000 + Y × 100 + Z` : il augmente à chaque version, ce qu'Android exige pour une mise à jour.

## Ce que fait une publication

Pousser une étiquette `vX.Y.Z` lance le workflow **Publier une version** :

1. il vérifie que l'étiquette suit le fichier `VERSION` ;
2. il lance les tests du protocole et du serveur ;
3. il fabrique `cocooning-deploiement.tar` (serveur, scripts, modèle de configuration) et son empreinte `SHA256SUMS.txt` ;
4. il crée la Release GitHub, avec les notes de la section correspondante de [CHANGELOG.md](../../CHANGELOG.md).

Il n'y a pas d'APK dans la Release : chaque couple fabrique le sien, avec l'adresse de son serveur, par le workflow **Fabriquer mon appli** de sa copie privée.

## Publier

```bash
git switch main && git pull
```

Mettez à jour `CHANGELOG.md` (section `## [1.0.1] - AAAA-MM-JJ`), le fichier `VERSION` et `versionName`/`versionCode`, puis :

```bash
git commit -am "Version 1.0.1" && git tag -a v1.0.1 -m "Cocooning 1.0.1" && git push && git push origin v1.0.1
```

## Signer l'APK de votre propre couple

Pour vos téléphones, utilisez soit le workflow **Fabriquer mon appli** dans une copie privée, soit Android Studio avec `config/signature.properties` (modèle : `config/signature.properties.example`). Dans les deux cas :

- la clé (`.jks` ou `.p12`) et ses mots de passe restent **hors de tout dépôt** ;
- gardez-en deux copies sûres : sans elle, plus de mise à jour possible sans désinstaller.

Pour vérifier la signature d'un APK (outil `apksigner` du SDK Android) :

```bash
apksigner verify --print-certs cocooning-1.0.1.apk
```

## Protéger la branche main

Dans **Settings, Branches, Add branch ruleset** (ou **Add rule**) sur `main` :

- **Require a pull request before merging** ;
- **Require status checks to pass** : `Compilation, tests et lint` et `Aucun secret dans le code` ;
- **Block force pushes** et **Restrict deletions**.

Et dans **Settings, Code security** : activez **Secret scanning** et **Push protection**, ainsi que **Dependabot alerts**.
