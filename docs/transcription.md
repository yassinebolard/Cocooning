# Texte des notes vocales

Exigence SHOULD du cahier des charges : lire une note vocale sous forme de texte, sans service
tiers. Choix validé par Yassine le 03/12/2026 : **Whisper base** embarqué dans l'APK.

## Ce que voit l'utilisateur

- Une icône à trois lignes dans chaque note vocale reçue ou envoyée, une fois le fichier sur le
  téléphone. Un toucher lance la transcription ; un cercle d'attente la remplace pendant le calcul.
- Le texte s'affiche sous la note. L'icône le replie ou le rouvre.
- « Aucune parole » si Whisper n'entend rien ; « Transcription impossible. » sous la saisie en cas
  d'échec.
- TalkBack lit « Texte de la note : … » avec la bulle. L'icône dit « Transcrire en texte »,
  « Masquer le texte » ou « Afficher le texte ».

## Vie privée

- Le son est déchiffré en mémoire, décodé en mono 16 kHz, puis transcrit par whisper.cpp sur le
  processeur du téléphone. Rien ne part sur le réseau, ni le son ni le texte.
- Le texte est rangé dans la base chiffrée de la messagerie (SQLCipher, table `transcriptions`,
  version 6), effacé avec le message (« pour moi » ou « pour tous »). Il n'est jamais envoyé à
  l'autre téléphone : chacun transcrit pour lui.
- Il fait partie de la sauvegarde et de l'export des données (`messages.json`).
- Les journaux de whisper.cpp sont coupés : ils peuvent contenir le texte reconnu.

## Technique

| Élément | Où |
|---|---|
| Moteur JNI, modèle dans l'APK | `core/transcription` (`WhisperLocal`, `whisper_jni.cpp`) |
| Versions et empreintes SHA-256 | `core/transcription/transcription.properties` |
| Décodage Opus vers 16 kHz, file d'attente | `core/medias/.../transcription` |
| Stockage | `SourceTranscriptionsRoom` dans `BaseMessagerie` |
| Bulle | `VoiceBubble(texteVocal = …)` dans le design system |

- whisper.cpp est téléchargé par CMake à la compilation, à la version et à l'empreinte du fichier
  de réglages. Le modèle `ggml-base-q5_1.bin` (environ 57 Mo) est téléchargé par la tâche Gradle
  `telechargerModeleWhisper`, vérifié, puis gardé dans `~/.gradle/caches/cocooning`. Aucun des deux
  n'est versionné dans git.
- Langue forcée en français, 4 fils de calcul au plus, une note à la fois.
- Qualité (04/12/2026) : recherche en faisceau à 5 candidats, volume remis à niveau avant le
  calcul (gain plafonné à 10), et courte consigne de style donnée à Whisper (`CONSIGNE` dans
  `WhisperLocal` : français parlé, ponctuation, chiffres en chiffres). Étape suivante possible :
  modèle small (environ 3 fois plus lent, APK plus lourd de 124 Mo).
- La bibliothèque arm64 vise ARMv8.2 avec demi-précision et produit scalaire (dotprod) : S25+,
  OPPO Reno 8 Lite, Fairphone 5. Sur un processeur plus ancien, l'icône n'apparaît pas au lieu
  de planter.
- whisper.cpp est compilé en `-O3` même dans l'APK de debug : sans optimisation, 10 s de son
  prenaient environ 20 s (04/12/2026).
- Mémoire : quelques centaines de Mo pendant le calcul. Le modèle reste ouvert 3 minutes après
  la dernière note (la suivante ne relit pas les 57 Mo), puis il est libéré, ou dès que l'appli
  passe en arrière-plan. Flash attention activée.

## Changer de modèle

Remplacer `modele.url` et `modele.sha256` dans `transcription.properties` (par exemple
`ggml-small-q5_1.bin`, environ 180 Mo, meilleur mais plus lent sur l'OPPO).
