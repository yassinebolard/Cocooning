<h1 align="center">Cocooning</h1>

<p align="center">
  <img src="docs/images/icone.png" alt="Icône de Cocooning" width="120"><br>
  <b>L'appli Android du couple : se parler, s'organiser et veiller l'un sur l'autre, sur votre propre serveur.</b>
</p>

<p align="center">
  <a href="LICENSE"><img alt="Licence AGPL-3.0" src="https://img.shields.io/badge/licence-AGPL--3.0-6B4FBB"></a>
  <img alt="Android 11 ou plus récent" src="https://img.shields.io/badge/Android-11%2B-3DDC84">
  <img alt="Version 1.0.0" src="https://img.shields.io/badge/version-1.0.0-9C8AD6">
  <a href="README.en.md"><img alt="English" src="https://img.shields.io/badge/lire_en-English-lightgrey"></a>
</p>

---

## Cocooning en deux mots

Cocooning réunit dans une seule appli tout ce qu'un couple se dit, se partage et s'organise. Les messages sont **chiffrés de bout en bout**, les données de santé **ne quittent pas le téléphone**, et le serveur est **le vôtre** : chez vous ou loué chez un hébergeur. Pas de publicité, pas de compte Google à créer, pas d'e-mail ni de mot de passe.

L'appli est gratuite et libre. Vous payez seulement votre serveur, si vous en louez un (quelques euros par mois).

> **Tous les couples sont les bienvenus.** La version 1.0.0 parle encore de « monsieur » et « madame » à quelques endroits, en particulier pour le suivi du cycle. Les couples de même sexe sont prévus : un chantier est ouvert pour rendre ces rôles neutres. Voir [Pour tous les couples](#pour-tous-les-couples).

## Ce que fait l'appli

| | Fonction | En pratique |
|---|---|---|
| 💬 | **Messagerie chiffrée** | Texte, notes vocales (avec leur texte, tiré sur le téléphone), photos, vidéos, GIF, réactions. |
| 🌙 | **Suivi du cycle** | Questions du jour, phases, prochaines règles. Tout reste sur le téléphone de la personne suivie ; l'autre reçoit seulement ce qu'elle choisit de partager. |
| 🔔 | **Notifications réglables** | Une par une, avec contenu masqué sur l'écran verrouillé. |
| 🆘 | **Bouton S.O.S** | Appui long de 3 secondes : alarme plein écran chez l'autre avec la position, SMS de secours si le réseau manque. |
| 📝 | **Notes partagées** | Listes, dessins, images, notes vocales, dossiers, corbeille, notes verrouillées. |
| 📅 | **Calendrier commun** | Dans l'agenda du téléphone, import et export `.ics`. |
| 🔐 | **Verrou et sauvegarde** | Code ou empreinte pour ouvrir l'appli, sauvegarde chiffrée par une phrase que vous seuls connaissez. |

## Captures

<p align="center">
  <img src="docs/images/accueil.png" alt="Accueil : phase du cycle, messages, agenda et notes" width="200">
  <img src="docs/images/invitation.png" alt="Invitation de l'autre par code QR" width="200">
  <img src="docs/images/sos.png" alt="Alerte S.O.S reçue, avec la position" width="200">
  <img src="docs/images/verrou.png" alt="Verrou de l'appli par code" width="200">
</p>

## Ce qu'il faut

| | Minimum |
|---|---|
| 📱 Téléphones | **Android 11 ou plus récent**, processeur 64 bits (tous les téléphones vendus depuis 2019 environ). Un téléphone par personne. |
| 🖥️ Serveur | Un petit serveur Linux (Debian 12 ou 13) avec 1 Go de mémoire : un mini-PC à la maison, ou un serveur loué chez OVHcloud ou ailleurs. |
| 🌐 Nom de domaine | Une adresse comme `cocooning.votre-nom.fr` (environ 10 € par an). |
| ⏱️ Temps | Environ une heure la première fois, en suivant les guides. |

Testé sur Samsung Galaxy S25+ (One UI) et OPPO Reno 8 Lite 5G (Android 13, ColorOS). L'appli marche avec ou sans les services Google : sans eux, les notifications passent par ntfy.

## Mettre Cocooning en place

Les guides sont écrits pour quelqu'un qui n'a jamais fait ça. Suivez-les dans l'ordre :

1. [Comprendre comment Cocooning fonctionne](docs/guides/01-comprendre.md) (5 minutes, sans rien installer)
2. Installer votre serveur, au choix :
   - [chez un hébergeur, par exemple OVHcloud](docs/guides/03-serveur-ovh.md) (le plus simple),
   - [à la maison, sur un mini-PC ou un Proxmox](docs/guides/02-serveur-maison.md).
3. [Choisir vos notifications : Firebase ou ntfy](docs/guides/04-notifications.md)
4. [Fabriquer votre appli, branchée sur votre serveur](docs/guides/05-fabriquer-appli.md)
5. [Installer l'appli sur vos téléphones Android](docs/guides/06-installer-android.md)
6. [Créer votre espace de couple et inviter l'autre](docs/guides/07-premier-espace.md)
7. Pour aller plus loin : [GIF avec Klipy](docs/guides/08-gif-klipy.md), [mettre à jour et sauvegarder](docs/guides/09-mises-a-jour-sauvegardes.md), [FAQ et dépannage](docs/guides/10-faq-depannage.md), [confidentialité et sécurité](docs/guides/11-confidentialite-securite.md).

Tous les guides : [docs/guides](docs/guides/README.md).

> **Pourquoi fabriquer son appli ?** L'adresse de votre serveur et vos réglages de notifications sont écrits dans l'appli au moment de la fabrication. Une appli toute faite ne connaîtrait pas votre serveur. Pas d'inquiétude : GitHub la fabrique pour vous en quelques clics, sans rien installer sur votre ordinateur.

## Comment ça marche

```mermaid
flowchart LR
    A[📱 Téléphone A] -->|HTTPS, contenu chiffré| S[🖥️ Votre serveur Cocooning]
    B[📱 Téléphone B] -->|HTTPS, contenu chiffré| S
    S -->|réveil sans contenu| N[🔔 Firebase ou ntfy]
    N --> A
    N --> B
```

Les messages sont chiffrés sur le téléphone avec le protocole Signal ([libsignal](https://github.com/signalapp/libsignal)). Le serveur transporte et garde des données qu'il ne sait pas lire. Il n'y a ni e-mail ni mot de passe : chaque téléphone a sa propre clé, rangée dans sa puce de sécurité.

## Pour tous les couples

Cocooning est pensé pour tous les couples. La version 1.0.0 vient d'un projet personnel et garde encore des traces de son point de départ :

- au premier lancement, chacun choisit « Une femme » ou « Un homme » ;
- le suivi du cycle est proposé à une femme, et le résumé partagé part vers un homme ;
- quelques textes disent « ton partenaire » ou « sa partenaire ».

Un couple de deux hommes peut utiliser tout le reste sans gêne. Un couple de deux femmes peut suivre ses cycles, mais le partage du résumé entre elles n'est pas encore possible. La suite prévoit des rôles neutres (« la personne qui suit son cycle », « la personne qui reçoit »), au choix de chacun. Vos idées sont bienvenues dans les [issues](../../issues).

## Contenu du dépôt

| Dossier | Rôle |
|---|---|
| `app/` | L'application Android (Kotlin, Jetpack Compose, Material 3) |
| `core/`, `feature/` | Les briques de l'appli, une par fonction |
| `backend/` | Le serveur (Kotlin, Ktor, SQLite) |
| `deploiement/` | Scripts d'installation du serveur (serveur loué, mini-PC, Proxmox) |
| `config/` | Modèles de configuration, un fichier par composant |
| `docs/guides/` | Les guides pas à pas |
| `docs/` | Notes techniques et décisions d'architecture (`docs/adr/`) |

## Contribuer

Les idées, les retours et le code sont bienvenus : voir [CONTRIBUTING.md](CONTRIBUTING.md) et le [code de conduite](CODE_OF_CONDUCT.md). Une faille de sécurité se signale en privé : voir [SECURITY.md](SECURITY.md).

D'autres fonctions sont en préparation (position partagée, mot doux sur l'écran verrouillé, widgets, contacts de confiance pour le S.O.S). Elles arriveront dans une prochaine version, une fois éprouvées.

## Licence

Cocooning est un logiciel libre sous licence **GNU AGPL-3.0** ([LICENSE](LICENSE)). La messagerie s'appuie sur libsignal, elle-même sous AGPL-3.0. En clair : vous pouvez utiliser, étudier, modifier et partager Cocooning ; si vous distribuez une version modifiée, ou la faites tourner pour d'autres sur un serveur, vous devez partager son code sous la même licence.

Les polices Baloo 2 et Montserrat sont sous licence SIL Open Font License 1.1. La liste des composants tiers et de leurs licences est dans [NOTICE](NOTICE), et dans l'appli (écran « À propos et licences », en bas de l'accueil).
