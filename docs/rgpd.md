# Données et RGPD

Ce qui est fait pour la partie RGPD du cahier des charges (section 7.2) : ENF-RGPD-01, 03 et 06,
et EF-CPT-06. La revue de sécurité MASVS (ENF-SEC-10) est un lot à part.

## Où trouver quoi

| Exigence | Dans l'appli | Code |
| --- | --- | --- |
| ENF-RGPD-03 accès, export, effacement en un écran | Réglages > Mes données | `:feature:donnees`, `app/di/DonneesApp.kt` |
| ENF-RGPD-06 politique lisible à l'installation | lien « Confidentialité » sur l'écran de bienvenue, et dans Mes données | `TextesConfidentialite.kt` |
| ENF-RGPD-01 accord explicite de madame avant le suivi | premier passage sur l'onglet Cycle | `EcranConsentementCycle`, `EtatProfils.consentementCycle` |
| ENF-RGPD-01, suite | « Mes règles ont commencé » de l'accueil ouvre l'onglet Cycle tant que l'accord manque | `ActionsAccueil.accordCycle` |
| EF-CPT-06 quitter l'espace | « Effacer mon compte » | serveur : `DepotDonnees.kt`, routes `GET` et `DELETE /v1/moi` |

## Voir

La carte « Ce téléphone » compte ce que gardent les bases (messages, notes, évènements, cycles,
jours notés) et le dossier des médias. La carte « Le serveur » vient de `GET /v1/moi`
(`DonneesServeur`) : date du compte, téléphones, voie de réveil (jamais le jeton lui-même),
sauvegarde, messages en attente, médias envoyés, notes et évènements communs. Le serveur n'en
connaît que le nombre et la taille : tout est chiffré par les téléphones.

## Exporter

Un .zip choisi par le sélecteur d'Android : `LISEZMOI.txt`, `profils.json`, `photos/`,
`messages.json`, `notes.json`, `calendrier.json`, `cycle.json` (s'il existe), `serveur.json`
(si le serveur répond). Les bases sont vidées table par table, sans les colonnes binaires (clés
et vignettes des médias). Jamais la base Signal (clés secrètes). Les photos, vidéos et notes
vocales n'y sont pas (trop lourdes) : elles s'enregistrent depuis la conversation.

## Effacer

Deux niveaux, chacun derrière un écran de confirmation : liste de ce qui disparaît, le mot
`EFFACER` à taper, le code du verrou s'il est actif, puis un bouton rouge qui ne s'allume
qu'après. Refusé pendant une alerte S.O.S (émise ou reçue en cours).

- **Effacer le cycle** (madame) : `clearAllTables` sur la base du cycle, exports en cache
  supprimés, rappel du questionnaire annulé, accord retiré et partage coupé (le résumé disparaît
  chez monsieur à la synchro suivante). Le compte ne bouge pas.
- **Effacer mon compte** : d'abord `DELETE /v1/moi` (il faut le réseau, sinon le serveur garderait
  le compte), puis l'agenda « Cocooning » est retiré du Calendar Provider, puis
  `ActivityManager.clearApplicationUserData()` vide l'appli d'un coup (bases, préférences, clés du
  Keystore, médias, alarmes, tâches, notifications). Cocooning se ferme et repart de la bienvenue.

Côté serveur, tout de suite et dans une transaction : appareils (et leurs clés publiques et
pré-clés), jetons de notification, messages qui attendent ses téléphones, dépôts, sauvegarde et
transferts (fichiers compris), médias qu'il a envoyés et que tous ont reçus, membre. Ce qui est au
couple reste à l'autre : notes et calendrier communs, médias pas encore reçus (purgés ensuite par
les règles habituelles). Si c'est le dernier membre, tout l'espace part (notes, calendrier,
médias, invitations). Jetons d'accès révoqués, WebSocket fermée, les autres appareils sont
prévenus par le temps réel.

Chez l'autre membre, `SynchroProfilsApp` voit au prochain passage que le membre n'est plus dans
l'espace (`Synchroniseur.autresMembres`) : prénom, photo, humeur et résumé du cycle sont retirés,
ses appareils oubliés. Les messages déjà reçus restent : ils sont dans son téléphone.

Les sauvegardes du conteneur (export age quotidien, `CONSERVATION_JOURS`, 14 par défaut, et
sauvegardes Proxmox) gardent encore le compte effacé jusqu'à leur rotation : la politique de
confidentialité le dit. Si la rétention change, mettre à jour `TextesConfidentialite.kt`.

## Écart avec le cahier

EF-CPT-06 dit « supprimées du serveur sous 30 jours » : l'effacement est immédiat, ce qui
respecte l'exigence.

## Essais

- Serveur : `DonneesTest` (5 cas : accès sans jeton FCM, effacement complet, médias reçus ou
  attendus, dernier membre, appel sans compte).
- Écrans : `DonneesEcransTest` (androidTest de `:feature:donnees`) à 100 et 200 %, sur Android 13.
- Textes et règles du bouton : `TextesDonneesTest`.
- Essai réel le 01/12/2026 sur émulateur Android 13 (lecture seule) et serveur local : deux
  applis d'essai reliées, accord du cycle, export (.zip relu), effacement du cycle (l'accord est
  redemandé), effacement du compte de monsieur (appli vidée, il disparaît chez madame), puis de
  madame (base du serveur entièrement vide).
