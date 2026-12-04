# Questionnaire du cycle, signes d'ovulation et calendrier

Cahier des charges : EF-CYC-05 à 09, section 5.4.

## Ce que voit madame

- Onglet Cycle : carte « Point du jour » (Noté, Passé, En pause ou À remplir) et bouton « Calendrier ».
- Questionnaire : une section par question, des touches seulement (visages, puces, niveaux 1 à 5,
  curseur de douleur 0 à 10, compteur de température au 0,05 °C). Chaque touche est enregistrée
  aussitôt ; « Terminé » ferme, « Passer ce jour » coupe le rappel du jour (EF-CYC-08).
- Questions selon la phase du jour (`Questionnaire.questions`, EF-CYC-07) : humeur, émotions,
  énergie, sommeil et douleur chaque jour ; flux pendant les règles ; corps en phase ovulatoire et
  lutéale ; concentration les 5 derniers jours avant les règles prévues ou en retard. Une question
  déjà répondue reste affichée.
- Réglages (icône en haut du questionnaire) : Rappel et son heure, Pause, Signes d'ovulation.
  Tout est coupé par défaut.
- Calendrier (EF-CYC-09) : règles saisies (rose plein), prévues (cercle rose), fenêtre fertile
  (jaune), ovulation (jaune avec un trait), jours notés (point). Un jour passé s'ouvre dans le
  questionnaire. Pas de prévision quand les règles sont en retard.

## Besoins du jour (section 5.4, « Besoins » et « Partage »)

Dernière question de chaque jour : Calme, Câlin, Écoute, Aide maison, Sortie, Espace (codes du
catalogue partagé `CatalogueHumeur`, rangés dans la colonne `besoins`). Rien ne part tout seul :
sous les questions, « Partager avec Yassine » propose « Mes besoins » et, si des émotions ont un
équivalent dans le catalogue, « Besoins et émotions » (`PartageJour`). L'envoi passe par le même
chemin que l'écran « Comment je me sens » (`changerMaHumeur`, messagerie chiffrée), remplace le
précédent et s'efface le lendemain à 4 h. L'humeur de 1 à 5, l'énergie, la douleur, le flux et
les signes ne partent jamais. Seulement pour le jour même. Pas de texte libre ici : il reste
dans « Comment je me sens ».

## Signes d'ovulation (EF-CYC-05)

Interrupteur propre au questionnaire, sans lien avec le partage : ces signes ne partent jamais
chez monsieur. Avec lui : température chaque jour, glaire hors des règles, test LH de 2 jours avant
la fenêtre fertile à 2 jours après l'ovulation estimée.

`DetectionOvulation` : trois températures de suite au-dessus des six précédentes, la dernière
d'au moins 0,20 °C (ovulation la veille de la première) ; sinon premier test LH positif (ovulation
le lendemain). Le résultat ne sert qu'à l'affichage chez madame (carte de phase et calendrier) ;
il ne change ni la phase ni le résumé partagé.

## Stockage et confidentialité

- Base `cocooning_cycle.db` (SQLCipher) passée en version 3 par AutoMigration : tables `journees`
  (une ligne par jour, ensembles en noms séparés par des virgules, température en centièmes) et
  `reglages_questionnaire`. Comprise dans la sauvegarde, comme le reste de la base.
- Les écrans (questionnaire, réglages, calendrier) passent par `EcranProtege` : captures bloquées
  selon Réglages > Captures d'écran.
- Rappel : `RappelQuestionnaire` (core:cycle), alarme non exacte sans permission spéciale,
  replanifiée au démarrage de l'appli. Notification « Point du jour », « Rappel » seulement sur
  l'écran verrouillé. Rien n'est ouvert chez un homme (pas de base du cycle).

## Essais

- Tests unitaires : `QuestionnaireTest`, `CalendrierCycleTest` (core:cycle).
- Sur appareil : `MigrationBaseCycleTest` (core:cycle, v2 vers v3) et `QuestionnaireEcranTest`
  (feature:cycle, police à 100 et 200 %).

## Graphiques (EF-CYC-10)

Onglet Cycle, bouton « Graphiques » sous « Calendrier ». Calcul dans `Evolution` (core:cycle),
écran `EcranGraphiquesCycle` (feature:cycle).

- Durée des cycles : une barre par cycle terminé (les 12 derniers), moyenne en pointillés. Une
  durée hors de 15 à 60 jours est une barre vide, laissée hors de la moyenne.
- Humeur (1 à 5), énergie (1 à 5) et douleur (intensité 0 à 10) notées dans le point du jour,
  sur 1, 3 (par défaut) ou 6 mois. Deux jours notés ne sont reliés que s'ils sont à 3 jours ou
  moins l'un de l'autre. Fond rose : jours de règles (durée habituelle si la fin manque).
- TalkBack lit chaque graphique en phrase (période, jours notés, moyenne, plus bas et plus haut ;
  chaque durée de cycle). À police agrandie, le graphique grandit et n'affiche qu'une étiquette
  sur deux ou trois sous les barres.
- Tout reste sur le téléphone de madame : rien de nouveau ne part chez monsieur. Captures bloquées
  comme le reste du Cycle (`EcranProtege`).
- Essais : `EvolutionTest` (core:cycle), `GraphiquesCycleTest` (feature:cycle) et, sur appareil,
  `GraphiquesEcranTest` (police à 100 et 200 %).

## Signaux à montrer à un médecin (EF-CYC-11) et 3114

Section 5.5 du cahier des charges. Calcul dans `SignauxMedicaux` et `Detresse` (core:cycle),
expressions du texte libre dans `ExpressionsDetresse` (core:profil). Tout est calculé sur le
téléphone de madame : rien ne part chez monsieur, au serveur ni dans une notification.

- Seuls les cycles terminés comptent (sauf le retard). Une durée hors de 15 à 60 jours est
  ignorée, comme dans les moyennes (des règles ont sans doute été oubliées).
  1. Cycles très irréguliers : les 3 derniers tous sous 24 ou au-dessus de 38 jours, ou plus de
     9 jours d'écart sur les 6 derniers (au moins 3).
  2. Règles longues ou très abondantes : plus de 8 jours parmi les 3 dernières règles, ou flux
     « très abondant » ou caillots sur au moins 2 des 3 derniers cycles.
  3. Douleurs qui augmentent : douleur pendant les règles des 3 derniers cycles, plus forte au
     dernier qu'au premier (ou d'au moins 7/10), et au moins un « Non » à « Calmée par un
     antidouleur ? » pendant le dernier. Cette question (Oui, Non, Pas pris) n'apparaît que pendant
     les règles avec une douleur d'au moins 5.
  4. Humeur très difficile avant les règles : sur les 2 derniers cycles, dans les 7 jours avant les
     règles, au moins 2 jours « mal » ou « très mal » avec triste, anxieuse, irritable ou débordée,
     au moins un « Oui » à la concentration, et une humeur meilleure en moyenne dans les 7 jours
     après le début des règles. Le mot TDPM n'est jamais affiché.
  5. Règles en retard de plus d'une semaine : plus de 7 jours après la fourchette prévue.
- `ModeSuivi` (Cycle, Grossesse, Pause) coupe tout le détecteur hors du mode Cycle. Seul le mode
  Cycle existe dans l'appli pour l'instant.
- Onglet Cycle : carte lavande « À montrer à un médecin » (stéthoscope, une ligne et un « ? » par
  signal), « Préparer le rendez-vous » ouvre l'export EF-CYC-13, « Masquer » la cache jusqu'à ce
  que la liste change.
- Détresse : humeur « très mal », ou « mal » ou « très mal » 3 jours de suite. Après « Terminé » du
  point du jour, la carte du 3114 remplace les questions (une fois par jour au plus). Le texte libre
  de « Comment je me sens » est vérifié aussi, avant de quitter l'écran (pas de mémoire du jour :
  seulement à l'envoi d'un texte inquiétant). Accès permanent : « Besoin de parler ? » dans l'aide
  de l'onglet Cycle. Les numéros ouvrent le composeur (ACTION_DIAL, aucune permission).
- Base du cycle en version 5 (AutoMigration depuis la 4) : colonne `journees.antidouleur` et table
  `memo_signaux` (signaux masqués, dernier jour où la carte du 3114 a été vue).
- Essais : `SignauxMedicauxTest`, `DetresseTest`, `ExpressionsDetresseTest`, `ResumePartageTest`
  (rien de nouveau dans le résumé partagé) et, sur appareil, `MigrationBaseCycleTest` (4 vers 5) et
  `SignauxEcranTest` (police à 100 et 200 %).

## Export pour le médecin (EF-CYC-13)

« Madame exporte ses données en PDF ou CSV pour un rendez-vous médical. » Entrées : icône de
partage en haut de l'onglet Cycle et « Préparer le rendez-vous » de la carte des signaux, toutes deux
vers `ExportCycleCle` (écran « Pour le médecin », captures bloquées comme le reste du Cycle).

- Choix en puces : période (3, 6, 12 mois, Tout ; 6 mois par défaut), format (PDF par défaut, CSV).
  Aperçu : nombre de cycles et de jours notés. « Inclure l'humeur » coupé par défaut, prénom
  facultatif vide par défaut. État vide « Rien à exporter ». Un « ? » explique que le fichier reste
  sur le téléphone tant qu'elle ne le partage pas.
- Contenu (`ExportCycle`, core:cycle) : en-tête « Suivi du cycle », période, date de génération ;
  résumé (cycles, durée moyenne, plus court, plus long, durée moyenne des règles : seuls les cycles
  terminés de 15 à 60 jours comptent) ; tableau des cycles ; tableau des jours notés (jour du cycle,
  flux et caillots, douleur 0 à 10, zones de douleur et signes du corps, concentration, antidouleur
  et signes d'ovulation seulement s'ils existent). Exclus : besoins, émotions, humeur (sauf choix),
  énergie, sommeil, libido, texte libre, partage avec monsieur. Pied de page « Données notées par
  l'utilisatrice dans Cocooning. » Aucune interprétation.
- PDF : `GenerateurPdf`, API Android `PdfDocument`, A4, tableaux paginés avec titres répétés et
  « Page n / total ». CSV : `GenerateurCsv`, UTF-8 avec BOM, point-virgule, CRLF, dates jj/mm/aaaa,
  un fichier en trois blocs ; guillemets, séparateurs et retours à la ligne échappés, formules
  neutralisées par une apostrophe.
- Fichiers (`FichiersExport`) : `cacheDir/exports` seulement (hors sauvegarde), anciens exports
  effacés à chaque export et, à l'ouverture de l'onglet Cycle, ceux de plus d'une heure. Partage par
  `FournisseurExport` (FileProvider `${applicationId}.export`, chemin `exports/` seul),
  ACTION_SEND + lecture seule + sélecteur d'Android. Jamais de MediaStore. Rien vers monsieur ni le
  serveur. Base du cycle inchangée (version 5, lecture seule).
- Essais : `ExportCycleTest`, `GenerateurCsvTest` et, sur appareil, `ExportFichiersTest` (PDF commence
  par %PDF, pagination, nettoyage, fournisseur limité à `exports/`, droit de lecture seul) et
  `ExportEcranTest` (police à 100 et 200 %, état vide, deux entrées).
