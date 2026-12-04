# Médias et notes vocales de la messagerie

Exigences : EF-MSG-02 à 06, ENF-SEC-03, ENF-SEC-08, ENF-RGPD-04, section 10 du cahier.
Architecture : ADR 0003, section 5.

## Ce que voit qui

| Qui | Voit |
|---|---|
| Le serveur Cocooning et Cloudflare | Un blob chiffré, sa taille, qui l'envoie, quand. Ni le type, ni la clé, ni le contenu. |
| Klipy (recherche de GIF) | Les mots tapés dans la recherche de GIF et l'adresse du serveur. Jamais l'adresse d'un téléphone, jamais un message. |
| Le téléphone | Le fichier reste chiffré sur le disque ; seule la base chiffrée garde sa clé. |
| La galerie | Rien, sauf si l'utilisateur touche « Enregistrer » dans la visionneuse. |

## Chiffrement

- Une clé AES-256 aléatoire par fichier (`ChiffreurMedia`, `:core:protocole`), transmise dans le
  message chiffré par Signal (`ContenuClair.pieceJointe`, champ 15).
- Construction STREAM : segments de 64 Kio en AES-256-GCM, nonce = préfixe aléatoire de 7 octets,
  numéro du segment, drapeau « dernier ». Un segment déplacé, tronqué ou ajouté est refusé.
- L'empreinte SHA-256 du blob est vérifiée après le téléchargement ; un blob falsifié devient
  « Indisponible ».
- La lecture d'une vidéo ou d'une note vocale déchiffre segment par segment (`LecteurMediaChiffre`,
  source Media3) : aucun fichier en clair sur le disque.

## Préparation (section 10)

| Média | Traitement | Limite après compression |
|---|---|---|
| Photo | 2560 px sur le grand côté, WebP qualité 85, EXIF retiré (position GPS comprise) | 10 Mo |
| GIF | gardé tel quel (galerie ou recherche Klipy) | 15 Mo |
| Vidéo | H.264 720p à 2,5 Mbit/s, 30 images/s au plus, toujours en SDR (HDR converti), son AAC (Media3 Transformer, encodeurs du téléphone) | 100 Mo |
| Note vocale | Opus mono 32 kbit/s dans un Ogg, forme d'onde de 64 valeurs | 15 minutes |

Vidéo lisible partout (correctif du 03/12/2026) : le Galaxy S25+ filme en HDR (HEVC 10 bits HLG).
Media3 garde le HDR par défaut et, comme le H.264 ne le porte pas, produisait du HEVC 10 bits que le
Pixel 6a (émulateur) ne lit pas. `TranscodeurVideo` demande donc toujours une conversion en SDR
(`PlanVideo` : OpenGL, puis MediaCodec à partir d'Android 12, puis sans limite d'images) et refuse
tout fichier produit qui n'est pas en H.264. Si rien ne marche : « Cette vidéo n'a pas pu être
convertie. », rien n'est envoyé ; la vidéo d'origine ne part jamais telle quelle (position GPS).
Une vidéo reçue que le téléphone ne sait pas lire affiche un message dans la visionneuse au lieu
d'un écran noir ; « Enregistrer » reste possible.

Les limites sont dans `LimitesMedias` (protocole) : le destinataire ignore un média qui les dépasse.
Les photos et vidéos prises avec l'appareil photo passent par `cache/capture/`, effacé après
chiffrement. Le chemin de la prise de vue survit à la recréation de l'écran. Si l'appareil
photo se ferme sans valider mais laisse une prise de vue complète (l'appareil photo de l'émulateur
plante en arrêtant une vidéo demandée par une autre appli), l'appli demande « Envoyer » ou
« Supprimer » ; rien ne part sans ce choix.

## Transport

- `Synchroniseur.deposerMedias` : morceaux de 8 Mio (`medias.tailleMorceau` du serveur), reprise au
  morceau près après une coupure, hors du verrou des messages (une vidéo lente ne retarde jamais
  un S.O.S). Le message part une fois le fichier déposé.
- `Synchroniseur.telechargerMedias` : téléchargement automatique, reprise, vérification, puis
  `POST /v1/medias/{id}/recu` pour que le serveur purge 30 jours après.
- Ménage : un fichier qu'aucun message n'utilise plus (message supprimé) est effacé une heure après.
- Les médias sont dans `noBackupFilesDir/medias` : ni dans le nuage de Google, ni dans la sauvegarde
  EF-CPT-08 (choix du 30/11/2026 ; l'historique des messages y est, les fichiers non).

## Écran

- « + » : Galerie (sélecteur d'Android, sans permission), GIF (recherche Klipy), Photo, Vidéo.
- Poids du fichier (et durée d'une vidéo) : absents de la bulle, montrés sous l'heure quand on la touche,
  masqués au toucher suivant. La durée d'une note vocale reste visible, « Réception… » et
  « Indisponible » aussi.
- Micro : maintenir pour enregistrer, relâcher pour envoyer, glisser vers la gauche pour annuler.
  TalkBack : un double toucher démarre, un autre envoie.
- Note vocale : lecture, pause, vitesse 1×, 1,5×, 2× (commune à toutes les notes).
- Photo, GIF, vidéo : vignette reçue avec le message (8 Ko au plus) tant que le fichier arrive ;
  visionneuse plein écran dans la fenêtre de l'appli (FLAG_SECURE), bouton « Enregistrer ».
- GIF : il tourne en boucle dans la conversation, sans toucher. Il n'est déchiffré (en mémoire) que
  s'il reste à l'écran 120 ms, décodé à la taille de la bulle, deux au plus à la fois. Il s'arrête
  hors de la partie visible de la liste, sous la visionneuse et en arrière-plan.
- Animations coupées sur le téléphone (échelle d'animation à 0, « Supprimer les animations ») : le
  GIF reste fixe avec un bouton lecture ; le toucher ouvre la visionneuse, où il tourne. Les
  aperçus de la recherche restent fixes (là, toucher envoie le GIF).

## Recherche de GIF (EF-MSG-04)

- Fournisseur : Klipy (Tenor a fermé son API le 30/06/2026 ; Discord est passé à Klipy). Choix de
  Yassine du 30/11/2026 : seuls les mots de la recherche sortent.
- Relais par le serveur : `GET /v1/gifs?q=&suite=` et `GET /v1/gifs/fichier?url=` (seulement en
  HTTPS chez le domaine du fournisseur, 15 Mo au plus).
- Clé : `gifs.cle` dans `/etc/cocooning/server.conf` (ou `COCOONING_GIFS_CLE`). Sans clé, l'appli
  affiche « Recherche de GIF non activée sur le serveur. ».

## Essais

- Tests JVM : `:core:protocole:test` (chiffrement, format), `:core:messagerie:testDebugUnitTest`,
  `:core:reseau:testDebugUnitTest` (`SynchroMediasTest` : coupure et reprise, falsification, purge,
  fichier disparu), `:backend:test` (`RechercheGifsTest`, avec un faux Klipy).
- 30/11/2026, deux émulateurs (Android 13 et Android 17) et un serveur local : note vocale dans les
  deux sens, lecture et vitesse ; photo 3000 × 2000 reçue en WebP 2560 × 1707 et enregistrée dans
  la galerie ; vidéo filmée, recompressée, reçue et lue ; GIF de la galerie ; recherche de GIF sans
  clé (message clair). Sur le serveur, seuls des blobs chiffrés (premier octet 01, aucune trace Ogg).
- Pas essayé : vraie clé Klipy, vidéo longue (100 Mo), réseau mobile lent, TalkBack, vrai
  téléphone (S25+, OPPO Reno 8 Lite).
- 30/11/2026, lecture automatique, émulateur Android 17 et serveur local, GIF de test de 900 × 600
  et 4,9 Mo, images dessinées en 4 s (`dumpsys gfxinfo`) : 41 ou 42 à l'écran, 0 en arrière-plan,
  8 ou 9 hors écran (comme avec le GIF fixe et le même écran), 0 avec les animations coupées, 41 dans
  la visionneuse, reprise dès le réglage rétabli. Aucun fichier de l'appli ne commence par `GIF8`.
  Pas essayé : Android 13, vrai téléphone, plusieurs GIF à l'écran, aperçus de la recherche, rendu
  à l'œil (les captures sont noires, FLAG_SECURE).
