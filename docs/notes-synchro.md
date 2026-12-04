# Synchro des notes entre les deux téléphones

Au départ (29/11/2026), les notes vivaient sur chaque téléphone (`cocooning_notes.db`, SQLCipher,
comprise dans la sauvegarde EF-CPT-08). Tout est prêt pour la synchro sauf le transport :

- chaque note est un `DocumentNote` fusionnable (`core/notes`) : chaque champ garde sa dernière
  écriture (heure, puis auteur pour départager), chaque case de liste se fusionne à part, une
  suppression reste une pierre tombale. La fusion est commutative, associative et idempotente
  (tests `FusionTest`) : peu importe l'ordre d'arrivée, les deux téléphones finissent pareil
  (EF-NOT-06) ;
- `NotesRepositoryLocal` appelle `SynchroNotes.publier` à chaque écriture et fusionne ce que
  `SynchroNotes.recues` lui donne. Aujourd'hui, `SynchroNotesAbsente` ne fait rien.

Il reste à choisir comment les documents passent d'un téléphone à l'autre.

## Option A (recommandée) : clé de couple et dernier état sur le serveur

C'est ce que prévoit l'ENF-SEC-01 (« clé de couple dérivée pour les données partagées,
AES-256-GCM ») et le schéma d'architecture (le serveur « synchronise notes et calendrier »).

- Le premier membre crée une clé AES-256 aléatoire à la création de l'espace et l'envoie à
  l'autre dans un message Signal (chiffré de bout en bout). Chaque téléphone la garde dans ses
  préférences chiffrées (Keystore) ; elle entre dans la sauvegarde pour un nouveau téléphone.
- Le serveur garde, par espace, la dernière version chiffrée de chaque note : `PUT
  /v1/notes/{id}` (blob AES-GCM, numéro d'ordre) et `GET /v1/notes?depuis=n`. Il ne lit rien.
- Réveil et WebSocket déjà en place : « nouveaux » déclenche aussi la relève des notes.
- Un téléphone neuf ou restauré retrouve toutes les notes, même vieilles de plus de 30 jours.

Coût : une table et deux routes côté serveur, la clé de couple à distribuer, la même clé
servira au calendrier.

## Option B : les notes dans la messagerie Signal

Chaque écriture part comme un message spécial (`ContenuClair.note`) vers les appareils de
l'autre, par la boîte aux lettres existante.

- Rien à ajouter au serveur, chiffrement Signal par appareil.
- Mais la boîte ne garde que 30 jours : un téléphone neuf ne retrouve que ce que la sauvegarde
  contient, et chaque note voyage une fois par appareil destinataire.

## Décision

**Option A, choisie par Yassine le 29/11/2026 et en place** (branche `feature/notes-synchro`) :

- serveur : table `notes` (espace, id, seq, contenu chiffré), `GET /v1/notes?depuis=n`,
  `PUT /v1/notes/{id}` avec `base` = version vue ; une version dépassée est refusée (409
  `version_depassee`) avec la version actuelle, que le téléphone fusionne avant de renvoyer ;
- clés : `TrousseauCouple` dans les préférences chiffrées. La première clé est créée quand une
  note doit partir, et le trousseau part chez l'autre membre par Signal (`ContenuClair.clesCouple`)
  jusqu'à ce qu'il l'ait reçu. Si chacun en a créé une, les deux trousseaux se complètent et la
  plus petite clé chiffre ; les autres servent à relire ;
- chiffrement : AES-256-GCM, nonce aléatoire, données associées « espace et note » ;
- appli : synchro des notes juste après celle des messages (même WebSocket, même réveil FCM ou
  ntfy, même WorkManager), demandée à chaque écriture. Une note qu'on ne peut pas encore
  déchiffrer arrête la relève sans avancer, et sera relue quand la clé arrivera.

Essai à deux émulateurs le 29/11 : une note créée ou modifiée sur un téléphone apparaît sur
l'autre en 2 s environ, dans les deux sens ; le serveur ne garde que du chiffré.

## Format 2 (03/12/2026)

Depuis la refonte « façon Samsung Notes », les notes sont au format 2 en blocs, avec dossiers et
corbeille, sur la table `notes2` du serveur. Le transport et la clé de couple ci-dessus ne
changent pas. Voir docs/adr/0006-notes-format-2-en-blocs.md.

## Images des notes (lot 3)

Une image est un bloc `image` dont la pièce jointe cite un média du serveur. Le téléphone choisit
l'identifiant du média (UUID) et le chiffre par une clé propre, rangée dans la note : le bloc entre
dans la note tout de suite, même hors ligne, et le fichier part à la synchro suivante, avant les
notes. Le serveur garde ces médias « persistants » sans la purge de 30 jours des messages ; un
téléphone les supprime quand le bloc est retiré ou la note supprimée pour de bon (`DELETE
/v1/medias/{id}`, une fois par téléphone). Ils sont hors sauvegarde, comme ceux des messages : un
téléphone restauré les retélécharge. Côté téléphone : `MediasNotes` (core/notes) et
`ImagesNotesApp` (app).
