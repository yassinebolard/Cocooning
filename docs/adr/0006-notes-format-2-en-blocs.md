# ADR 0006 : notes au format 2, en blocs, façon Samsung Notes

- Statut : **acceptée** par la MOA (Yassine) le 03/12/2026 (« Oui, fusion bloc par bloc »)
- Exigences : EF-NOT-01 à 07, EF-NTF-04, ENF-SEC-01
- Proposition complète (expérience, lots) : https://claude.ai/artifact/MYh4aToEDrNuRFoXPK3Nc1
- Complète docs/notes-synchro.md (option A : clé de couple, dernier état sur le serveur)

## Décision

Une note n'est plus « titre + texte + cases » mais une suite de **blocs** ordonnés :
paragraphe mis en forme (texte, plages de style, forme : normal, titre, puce, numéro), case,
image, dessin, vocal. Elle est rangée dans un **dossier** (document synchronisé à part) et passe
par une **corbeille** de 30 jours avant d'être supprimée pour de bon.

- Chaque champ garde sa dernière écriture (estampille heure puis auteur), comme au format 1.
  La fusion se fait **bloc par bloc** : deux blocs modifiés hors ligne se gardent tous les deux ;
  un même paragraphe modifié des deux côtés garde la version la plus récente en entier.
- Positions fractionnaires : on insère entre deux voisins sans renuméroter.
- Le format est complet dès le lot 1 (pièce jointe chiffrée avec sa propre clé, transcription,
  verrou) : un téléphone qui ignorerait un champ le perdrait en renvoyant la note.
- Corbeille : `corbeilleLe` (heure, ou null). Restaurer écrit null : la plus récente des deux
  actions gagne. Après 30 jours, n'importe quel téléphone pose la pierre tombale `supprimee`.
  Une note laissée vide part directement en pierre tombale.
- Les 6 catégories deviennent des dossiers aux identifiants fixes (`cat-Courses`...), au contenu
  et à l'estampille fixes : chaque téléphone peut les créer sans doublon. « Autre » = sans dossier.

## Stockage et synchro

- Téléphone : Room version 3, table `carnet` (notes et dossiers, JSON `ObjetCarnet`), curseur
  du flux 1 dans `etat_synchro_notes`. L'ancienne table `notes` reste telle quelle, en secours.
- Serveur : table `notes2`, routes `GET /v1/notes2` et `PUT /v1/notes2/{id}`, mêmes règles que
  `/v1/notes` (409 `version_depassee`). Données associées du chiffrement : `cocooning-carnet-v2`.
- L'ancienne table `/v1/notes` n'est plus écrite. Elle est **relue** à chaque synchro pendant la
  transition : une note qu'y dépose un téléphone pas encore à jour est convertie et fusionnée.

## Migration (Room 2 vers 3)

La conversion est **déterministe** : elle ne dépend que de la note, garde chaque estampille et
tire les identifiants des blocs de celui de la note (`<note>-texte` pour le texte, l'identifiant
d'origine pour chaque case). Les deux téléphones convertissent chacun de leur côté et obtiennent
le même document : la fusion les confond, rien ne se double. Les notes déjà supprimées restent
supprimées. Tout part au serveur à la synchro suivante, sans notification.

## Conséquences

- Installer la nouvelle version sur les deux téléphones le même jour : un téléphone encore au
  format 1 ne voit pas les notes écrites au format 2 (l'inverse marche).
- Fusion caractère par caractère (Automerge, Yjs) écartée : bibliothèque native lourde et
  document qui grossit à chaque frappe, pour un cas rare dans un couple.
- Historique des versions (lot 2) : local, avec le texte perdu dans une fusion marqué « Conflit ».
- À trancher au lot 3 : médias persistants côté serveur, et place des pièces jointes dans la
  sauvegarde (qui exclut aujourd'hui les médias).
- À un lot suivant, une fois les deux téléphones à jour : arrêter la relève de `/v1/notes`,
  supprimer la table `notes` du serveur et du téléphone.
