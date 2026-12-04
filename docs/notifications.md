# Notifications

Cahier des charges : EF-NTF-04 à 07, EF-ONB-13. Choix validés le 01/12/2026.

## Réglages > Notifications

Les valeurs par défaut sont dans `core/profil/.../ReglagesNotifications.kt`.

| Réglage | Qui | Défaut |
|---|---|---|
| Messages, Humeur et besoins, Calendrier, Notes | tous | actifs |
| Point du jour et son heure | femme qui suit son cycle | coupé |
| Alertes du cycle et heure d'envoi | homme dont l'espace compte une femme | actives, 06:00 |
| Ne pas déranger (début, fin) | tous | coupé, 22:00 à 07:00 |
| Écran verrouillé : Discret, Tout, Rien | tous | Discret |
| S.O.S | renvoi vers Réglages > S.O.S (EF-NTF-07) | |
| Son et vibration | réglages d'Android, un canal par type | |

« Point du jour » est le même réglage que dans l'onglet Cycle (base du cycle), pas une copie.
Les canaux des rappels sont créés au démarrage, pour pouvoir régler leur son avant le premier.

## Heure d'envoi des alertes du cycle

Changement de phase et alerte avant les règles : avant l'heure choisie, elles attendent ; à partir
de cette heure, elles partent aussitôt. `AlarmeCycle` (alarme non exacte, sans permission) réveille
l'appli à l'heure ; la relève périodique rattrape une alarme perdue. Une alerte coupée, ou un
partage retiré pendant l'attente, ne part pas. Le texte est écrit au moment de l'envoi.

Messages et humeur restent immédiats. Les rappels du calendrier gardent l'heure de l'évènement.

## Ne pas déranger Cocooning

Pendant la plage, les notifications arrivent sans son, sans vibration ni bandeau
(`NotificationCompat.setSilent`) et restent dans le volet. Rien n'est perdu ni rejoué à la fin.
Sont concernés : messages, humeur, cycle, point du jour, rappels du calendrier.

**Le S.O.S n'est pas concerné** : `:feature:sos` publie ses propres notifications et ne lit pas la
plage. Les exceptions de l'ADR 0001 ne changent pas. La plage ne touche pas au « Ne pas déranger »
d'Android.

## Écran verrouillé (EF-NTF-06)

- **Discret** (défaut) : une phrase neutre, sans prénom ni contenu (« Nouveau message »,
  « Rappel », « Note partagée »…).
- **Tout** : la notification entière. Les canaux sont créés en « privé » et Android ne laisse pas
  l'appli changer ce réglage ensuite : la version publique est donc une copie de la notification.
- **Rien** : `VISIBILITY_SECRET`, Cocooning n'apparaît pas sur l'écran verrouillé.

Appliqué par `NotificationsVerrou.publier` (`core/profil/.../NotificationsVerrou.kt`) aux
messages, humeur, cycle, notes, rappels du calendrier et point du jour. Le S.O.S n'est pas concerné.

**Deux façons de cacher (03/12/2026).**

- Le téléphone masque lui-même le contenu sur l'écran verrouillé (« Masquer le contenu » de One UI,
  « contenu sensible » coupé ailleurs ; lu dans `lock_screen_allow_private_notifications`) :
  Cocooning publie la notification complète avec sa version neutre et Android s'occupe de tout,
  appli fermée comprise. Déverrouillé, on voit « Mylana : le message ». C'est le mode fiable.
- Le téléphone montre tout (cas du S25+ de Yassine) : Cocooning publie lui-même la version neutre
  écran éteint ou verrouillé et la remplace au déverrouillage (`USER_PRESENT`, `SCREEN_ON`, et à
  chaque synchro par `rattraper`). Depuis Android 14, une appli en arrière-plan ne reçoit ces
  annonces qu'à son prochain réveil : la notification peut rester « Nouveau message ». Réglages >
  Notifications l'indique sous « Écran verrouillé » et ouvre le réglage du téléphone.

**Verrou de l'appli (03/12/2026).** Tant que Cocooning demande son code (`Verrou.exigeraitCode` :
appli verrouillée, ou délai d'inactivité écoulé depuis son départ), toutes ses notifications sont
neutres, téléphone déverrouillé compris et quel que soit le choix (même « Tout »). Le code tapé,
elles montrent de nouveau leur contenu. Le délai qui s'écoule en arrière-plan est rattrapé à
l'extinction de l'écran et à chaque synchro. Voir aussi `docs/verrouillage.md`.

Essai sur appareil : `NotificationsVerrouAppareilTest` (`:core:profil:connectedDebugAndroidTest`,
éteint et rallume vraiment l'écran).

## Notes partagées (EF-NTF-04)

Quand l'autre membre ajoute, modifie ou supprime une note, une seule notification les résume
(« Myla a modifié « Courses » », « Myla a modifié 3 notes »). Elle est remplacée à chaque
changement et ne sonne qu'à sa première apparition (`setOnlyAlertOnce`) : une note écrite à deux
ne fait pas vibrer à chaque mot. Elle disparaît quand l'onglet Notes s'ouvre.

Pas de notification : appli à l'écran, ses propres écritures, une note encore vide, la toute
première relève (nouveau téléphone, restauration). Calcul dans `core/notes/.../ChangementNote.kt`,
texte dans `app/.../di/NotificationsNotes.kt`.

## Essais

- Unitaires : `ReglagesNotificationsTest`, `SynchroCycleAppTest`, `ChangementNoteTest`,
  `SynchroNotesTest`, `NotificationsNotesTest`.
- Sur appareil : `NotificationsEcranTest` (police à 100 et 200 %), Android 13. Espresso ne tourne
  pas sur l'émulateur API 37.
- Émulateur Android 13, notification de message : un bip hors plage, aucune alerte sonore dans le
  journal système pendant la plage, notification toujours présente dans le volet.
