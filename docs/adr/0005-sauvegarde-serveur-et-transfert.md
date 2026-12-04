# ADR 0005 : sauvegarde quotidienne sur le serveur, transfert par QR code, profil

- Statut : **acceptée** par la MOA (Yassine) le 01/12/2026 (« ok » aux trois recommandations)
- Exigences : EF-CPT-05, EF-CPT-08, EF-CPT-09, EF-NTF-06
- Complète l'ADR 0002 (format du fichier, phrase de récupération)

## Sauvegarde automatique (EF-CPT-08)

- La phrase n'est jamais enregistrée. À l'activation, deux dérivations Argon2id (64 Mio,
  3 passes) : la clé du fichier, avec un sel aléatoire écrit dans l'en-tête comme pour un export,
  et le **localisateur**, avec un sel fixe propre à cet usage. Seuls la clé et le localisateur sont
  gardés, dans les préférences chiffrées par le Keystore (`sauvegarde_auto_cle`,
  `sauvegarde_auto_localisateur`). Ils partent dans la sauvegarde : un téléphone restauré continue
  sans redemander la phrase.
- Chaque jour (WorkManager, réseau et batterie suffisante, moins de 20 h après la précédente :
  rien), le contenu est scellé avec la clé gardée et déposé par `PUT /v1/sauvegarde`, en-tête
  `Cocooning-Localisateur`. Le fichier garde le format COCOSAV de l'ADR 0002 : il s'ouvre avec la
  phrase, comme un export.
- Le serveur range une sauvegarde par membre, remplacée à chaque dépôt, et ne garde que le
  SHA-256 du localisateur. Un nouveau téléphone la retrouve **avec la phrase seule**
  (`POST /v1/sauvegarde/recuperer`, sans compte, 10 essais par heure et par adresse).
- Conséquence : deux membres ne peuvent pas avoir la même phrase (409 `phrase_deja_utilisee`,
  l'appli demande d'en choisir une autre).
- Contenu : les bases cycle, messagerie (historique), notes, calendrier et les préférences.
  **Jamais** les clés de la messagerie (`cocooning_signal.db`, ADR 0003) ni les médias.
- Une sauvegarde réussie compte comme un export : le rappel de l'accueil se tait.

## Transfert par QR code (EF-CPT-09)

- L'ancien téléphone scelle le même contenu avec une clé aléatoire de 32 octets (algorithme 2
  du format, sans Argon2id) et le dépose (`POST /v1/transferts`). Le QR code porte
  `COCOONING-TRANSFERT:<id>.<clé>` : la clé ne passe jamais par le serveur.
- Le nouveau téléphone lit le QR (ZXing, sans services Google), retire le fichier
  (`GET /v1/transferts/{id}`, sans compte, une seule fois, 15 min), l'ouvre, le remet en place
  et redémarre. Le secret de récupération venu des préférences fait reprendre la place de
  l'ancien (ADR 0004) : l'ancien est coupé et le partenaire voit « code de sécurité changé ».
- L'ancien guette `GET /v1/transferts/{id}/etat` et affiche « Transfert terminé ». Capture
  d'écran bloquée sur le QR code.
- Marche entre marques et sans être sur le même Wi-Fi ; l'identifiant n'est gardé que haché.

## Profil (EF-CPT-05) et notifications

- Photo carrée de 512 px en JPEG (150 Ko au plus, sans EXIF) et couleur parmi 8, envoyées avec
  le profil par la messagerie chiffrée (`ContenuClair.Profil` champs 3 et 4). Photos rangées dans
  les préférences chiffrées (`profil_photo_<membre>`), donc dans la sauvegarde.
- Notification de message en conversation : photo du partenaire (ou initiale sur sa couleur) à la
  place de l'icône de l'appli, prénom et aperçu des messages non lus quand le téléphone est
  déverrouillé. Écran verrouillé : la version publique dit seulement « Nouveau message »
  (EF-NTF-06, choix de Yassine du 01/12/2026). FCM ne transporte toujours rien (ENF-SEC-07).

## À faire

- Redéployer le serveur (tables `sauvegardes` et `transferts`, dossier `sauvegardes` à côté de
  celui des médias sur le CT 104).
- Essai réel à deux téléphones : sauvegarde nocturne, restauration par phrase, transfert QR.
