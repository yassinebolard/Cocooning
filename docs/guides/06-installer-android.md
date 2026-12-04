# 5. Installer l'appli sur Android

## Votre téléphone est-il compatible ?

| | Exigence |
|---|---|
| **Version d'Android** | **Android 11 ou plus récent** (Android 11, 12, 13, 14, 15, 16...). Android 10 et plus ancien ne sont pas pris en charge. |
| **Processeur** | 64 bits (ARM64). C'est le cas de presque tous les téléphones vendus depuis 2019. |
| **Marques** | Toutes les marques Android : Samsung, Oppo, Xiaomi, Google Pixel, OnePlus, Motorola, Fairphone... |
| **Services Google** | Pas obligatoires : sans eux, utilisez ntfy pour les notifications. |
| **iPhone** | Non, Cocooning n'existe que sur Android pour l'instant. |
| **Place** | Environ 200 Mo de libre (l'appli embarque la reconnaissance vocale, qui travaille sur le téléphone). |

Testé sur Samsung Galaxy S25+ (One UI) et OPPO Reno 8 Lite 5G (Android 13, ColorOS 12).

### Trouver sa version d'Android

**Paramètres**, puis **À propos du téléphone** (tout en bas), puis :

- Samsung : **Informations sur le logiciel**, ligne **Version Android** ;
- Oppo, Realme, OnePlus : **Version**, ligne **Version Android** ;
- Xiaomi : ligne **Version d'Android** ;
- Pixel et autres : ligne **Version d'Android**.

Le chiffre doit être **11 ou plus**.

## Installer le fichier APK

L'appli ne passe pas par le Play Store : vous installez le fichier `.apk` que vous avez [fabriqué](05-fabriquer-appli.md). Faites-le sur **les deux téléphones**, avec **le même fichier**.

1. **Envoyez l'APK sur le téléphone** : par câble USB, par e-mail à vous-même, ou en le téléchargeant directement depuis GitHub sur le téléphone (onglet Actions de votre dépôt privé, en étant connecté).
2. Sur le téléphone, ouvrez l'appli **Fichiers** (ou **Mes fichiers** chez Samsung), dossier **Téléchargements**, et touchez `cocooning-1.0.0.apk`.
3. Android prévient que l'installation d'applis inconnues est bloquée. Touchez **Paramètres**, activez **Autoriser depuis cette source**, puis revenez en arrière.
4. Touchez **Installer**.
5. Si **Google Play Protect** affiche « Application non reconnue » : touchez **Plus de détails**, puis **Installer quand même**. C'est normal pour une appli hors du Play Store. Si Play Protect propose d'envoyer l'appli pour analyse, vous pouvez refuser.
6. Touchez **Ouvrir**. 🎉

Après l'installation, vous pouvez retirer l'autorisation donnée à l'étape 3.

## Les autorisations demandées

Au premier lancement, Cocooning demande quelques autorisations. Chacune a une raison :

| Autorisation | Pourquoi |
|---|---|
| Notifications | Recevoir les messages et les alertes S.O.S. |
| Position | Envoyer votre position **seulement pendant une alerte S.O.S**. |
| Micro | Les notes vocales. |
| Appareil photo | Scanner le code QR de l'invitation, prendre une photo. |
| Calendrier | Ranger le calendrier commun dans l'agenda du téléphone. |
| SMS et contacts (facultatifs) | Le SMS de secours du S.O.S quand Internet manque, envoyé au contact que vous choisissez. |
| Biométrie | Ouvrir l'appli ou arrêter une alerte avec votre empreinte. |
| Alarmes et rappels, plein écran, Ne pas déranger | Que l'alerte S.O.S sonne même téléphone en silencieux. |
| Pas d'optimisation de batterie | Que l'appli ne soit pas endormie par le téléphone. |

Les réglages propres à chaque marque (Samsung, Oppo...) sont proposés par l'appli elle-même : suivez-les jusqu'au bout.

## Mettre à jour l'appli

Fabriquez la nouvelle version ([guide 4](05-fabriquer-appli.md), étape 4) et installez le nouvel APK **par-dessus** l'ancien, sans désinstaller : vos données sont gardées. Cela ne marche que si l'APK est signé avec **la même clé** : gardez-la bien.

Suite : [créer votre espace de couple](07-premier-espace.md).
