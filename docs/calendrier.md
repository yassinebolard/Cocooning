# Calendrier commun (EF-CAL-01 à 05)

Écrit le 30/11/2026 sur la branche `feature/calendrier`.

## Où vivent les évènements

- **Dans Cocooning d'abord.** Chaque évènement est un `DocumentEvenement` fusionnable champ par
  champ, exactement comme une note (`core/agenda`, réutilise `Estampille` et `Registre` de
  `core/notes`). Base `cocooning_agenda.db`, SQLCipher, comprise dans la sauvegarde EF-CPT-08.
- **Partagés par le serveur, chiffrés (EF-CAL-05).** Même mécanisme que les notes
  (docs/notes-synchro.md, option A) : même clé de couple, AES-256-GCM, le serveur garde la
  dernière version chiffrée de chaque évènement dans sa table `agenda` (routes `GET /v1/agenda`
  et `PUT /v1/agenda/{id}`, mêmes formes et mêmes règles que `/v1/notes`). Les données associées
  du chiffrement sont `cocooning-agenda-v1|espace|id` : le serveur ne peut pas faire passer une
  note pour un évènement. Synchro juste après celle des notes (même WebSocket, même réveil).
- **Recopiés dans l'agenda du téléphone (EF-CAL-03), si l'utilisateur l'active.** Agenda local
  « Cocooning » du Calendar Provider (`ACCOUNT_TYPE_LOCAL`), en lecture seule pour les autres
  applis (`CAL_ACCESS_READ`) : on modifie dans Cocooning, la copie suit. Écrit comme adaptateur
  de synchro du compte local ; empreinte de chaque évènement dans `SYNC_DATA1` pour ne réécrire
  que ce qui change. Couper la copie supprime l'agenda « Cocooning » du téléphone.
- **Agendas du téléphone importés en lecture (EF-CAL-04).** L'utilisateur choisit lesquels ; ils
  sont lus à la volée (`CalendarContract.Instances`), jamais copiés ni envoyés.

Pourquoi pas le Calendar Provider comme source : il n'est pas chiffré, chaque appli autorisée peut
y écrire, et Cocooning doit marcher même sans l'autorisation agenda.

## Choix faits (à confirmer par Yassine, voir le fil)

1. Qui voit quoi : tout évènement est partagé, sauf s'il est marqué « Privé » (rangé avec
   `prive = 1`, jamais envoyé). Un évènement partagé qui devient privé est supprimé chez tous
   (pierre tombale) et recréé, privé, sous un autre identifiant.
2. Agendas importés : visibles seulement sur ce téléphone.
3. Rappels : donnés par Cocooning (`RappelsAgenda`, une alarme exacte à la fois, permission
   `USE_EXACT_ALARM`), seulement chez les membres concernés (« Pour qui »). Pour une journée
   entière, le délai part de 9 h. Pas de rappel écrit dans la copie du téléphone (pas de double
   alarme). Un rappel en retard de plus de 12 h (téléphone éteint) n'est plus notifié.

## Répétitions

Jamais, chaque jour, semaine, mois, année, sans date de fin. Dépliées dans le fuseau de l'auteur,
avec les règles de la RRULE envoyée au téléphone (un mensuel du 31 saute les mois sans 31).

## Écrans

Onglet Calendrier (drapeau `OngletsPrincipaux.CALENDRIER_PRET` remis à vrai) : vues Mois (grille
et liste du jour choisi), Semaine, Jour, Liste (60 jours) ; bouton « Nouvel évènement » ; roue
dentée vers « Agenda du téléphone ». Carte Calendrier de l'accueil : le prochain évènement à venir
ou en cours dans les 30 jours, absente sinon.

## Règles prévues dans le calendrier (EF-CAL-06, 03/12/2026)

- Interrupteur « Mes règles prévues » dans « Agenda du téléphone », montré seulement sur le
  téléphone qui suit son cycle, coupé par défaut (`ReglagesAgenda.reglesCycle`).
- Les trois prochaines règles prévues (`ReglesPrevues` dans `core:cycle`, milieu de la
  fourchette, durée habituelle) s'affichent en journées roses au libellé discret « Cycle »
  (`ReglesDansAgenda`). Elles ne s'ouvrent pas, ne sonnent pas et ne vont jamais au serveur en
  clair.
- Si la copie est active, elles sont aussi écrites dans l'agenda local « Cocooning » du
  téléphone (jamais dans un agenda en ligne).

### Chez monsieur (accord à part de madame)

- Réglages du partage du cycle chez madame : interrupteur « Règles prévues dans son agenda »
  (`ReglagesPartageCycle.reglesAgenda`), coupé par défaut, distinct de « Mes prochaines
  règles ». Coupé, aucune de ces dates ne part.
- Actif, le résumé filtré EF-CYC-12 porte les mêmes périodes que chez elle
  (`ResumeCycle.reglesPrevues`, `ContenuClair.ResumeCycle` champ 11), seulement celles qui
  commencent après aujourd'hui : un jour prévu déjà passé trahirait un retard. Le résumé
  passe par Signal, le serveur ne relaie qu'un message chiffré : aucun changement serveur.
- Chez monsieur, elles s'affichent dans le calendrier Cocooning et, si sa copie vers l'agenda
  du téléphone est active, dans l'agenda local « Cocooning » (`ReglesAgendaPartagees`). Copie
  coupée chez lui : rien n'est écrit.
- Madame coupe l'interrupteur, ou tout le partage : le résumé suivant arrive sans les dates, la
  copie est refaite et les journées « Cycle » déjà écrites chez lui sont supprimées.
- Compatibilité : un résumé ou un état enregistré par une version précédente se lit sans ce
  champ (liste vide) ; une version précédente ignore le champ 11.

## Import et export .ics (EF-CAL-07, 04/12/2026)

- Analyse et génération maison (`core/agenda/ics`), sans dépendance ni réseau, RFC 5545 :
  lignes pliées à 75 octets UTF-8, échappements, journées (`VALUE=DATE`, fin exclue), fuseau de
  l'auteur (`TZID` et `VTIMEZONE` tirés des règles de Java), répétitions simples, rappel
  (`VALARM`, compté depuis 9 h pour une journée, comme dans Cocooning).
- Export : icône partage du calendrier, période (3 mois, 1 an, Tout), évènements cochés, puis
  « Partager » (fichier dans `cacheDir/ics`, servi par `FournisseurIcs` à la seule appli choisie)
  ou « Enregistrer » (sélecteur d'Android). Ni « Pour qui » ni l'auteur ne sont écrits ; un
  évènement privé porte `CLASS:PRIVATE`.
- Règles prévues : jamais dans un export, sauf l'interrupteur « Ajouter « Cycle » », coupé à
  chaque ouverture de l'écran et montré seulement si des règles s'affichent dans ce calendrier.
- Import : icône fichier (sélecteur d'Android) ou ouverture d'un .ics depuis une autre appli
  (filtre `VIEW` sur `text/calendar`). Aperçu, destination « Nous deux » ou « Privé », puis
  « Ajouter ». Rien n'est écrit avant.
- Sans doublon : l'identifiant Cocooning se déduit de l'UID (`IdentifiantsIcs`) ; un export de
  Cocooning garde le sien. Réimporter le même fichier, ou l'export de l'autre téléphone, n'ajoute
  rien (« Déjà là »).
- Repris au plus près, avec une remarque : répétition avec fin, nombre, intervalle ou exceptions
  (« Répétition non reprise », importé sans répétition), fuseau inconnu (« Heure à vérifier »).
  Ignorés : évènements annulés, exceptions d'une série (`RECURRENCE-ID`), sans date. Rappel
  ramené au délai proposé le plus proche. Fichier de plus de 4 Mo refusé.

## Reste à faire

- Copie vers un agenda en ligne (option de EF-CAL-03, avec avertissement).
- Date de fin d'une répétition, exceptions (« seulement cette fois »).
- Le serveur doit être redéployé (table et routes `agenda`) avant que deux téléphones réels se
  partagent le calendrier ; sans cela la synchro du calendrier échoue en silence (404) et
  reprend d'elle-même après le déploiement.

## Essai à deux émulateurs (30/11/2026)

Pixel_7 (Yassine) et Pixel_7_B (Myla), API 37, serveur local de la branche (port 8090) :

- évènement créé chez Yassine, visible chez Myla avec « Nous deux » ; lieu modifié chez Myla,
  reçu chez Yassine en 2,5 s environ (relevé d'écran compris) ;
- évènement « Privé » : absent chez Myla et du serveur ; la table `agenda` du serveur ne
  contient aucun texte en clair ;
- « Pour qui : Moi » chez Yassine s'affiche « Yassine » chez Myla ;
- copie : agenda « Cocooning » créé dans le Calendar Provider (accès lecture, 200), évènements
  privé compris, sans alarme ;
- import : demande d'autorisation au moment de « Autoriser l'accès », agenda local « Travail »
  coché, son évènement affiché avec « Téléphone : Travail » et jamais envoyé ;
- rappels « 10 min avant » à 13 h 50 : les deux chez Yassine, seulement « Nous deux » chez Myla ;
  alarme suivante posée pour le lendemain 9 h ;
- carte Calendrier de l'accueil avec le prochain évènement, absente tant qu'il n'y en a pas.

Pas essayé : Android 13 (Pixel_6a occupé, inscrit sur la prod), TalkBack de bout en bout,
téléphone redémarré entre deux rappels, Google Agenda réel.
