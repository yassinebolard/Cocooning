# S.O.S réel

Le S.O.S de l'appli (cahier, section 6 ; EF-SOS-02 à 10, EF-NTF-07) reprend ce que le
prototype (`docs/prototype-sos.md`) a prouvé, branché sur la messagerie chiffrée et le serveur.
Choix de l'ADR 0001 : option A « en bonus » pour le Ne pas déranger, repli sur B.

## Chemin d'une alerte

1. Accueil : maintien de 3 s puis 5 s annulables (`SosButton`). À 0 s, `CentraleSos.declencher`
   démarre `ServiceAlerteSos` (service au premier plan de type localisation) et ouvre
   `AlerteEmiseActivity`.
2. Le service envoie tout de suite le début de l'alerte avec la dernière position connue et la
   batterie, puis la position la plus récente toutes les 10 s, sans limite de durée tant que la
   batterie tient (`LocationManager`, fournisseur « fused » en haute précision, sans services
   Google). Batterie basse : voir « Économie extrême ».
3. Chaque temps de l'alerte est un message Signal (`ContenuClair.sos`, champ 24 : début, position,
   reçue, vue, fin). Le serveur ne lit ni l'alerte ni la position. Le message est marqué
   `urgent` : le serveur réveille alors le téléphone par FCM ou ntfy même si sa WebSocket semble
   ouverte. C'est la seule chose qu'il apprend.
4. Chez le partenaire, le réveil FCM relève la boîte tout de suite, dans la fenêtre où Android
   permet de démarrer un service au premier plan (`RecepteurFcm`, `Synchronisation.synchroniserMaintenant`).
   La voie ntfy fait pareil depuis son service. `ServiceSonnerieSos` note le son d'origine, repasse
   en mode sonnerie si l'accès Ne pas déranger est donné, monte le volume alarme, joue l'alarme en
   boucle et affiche `AlerteRecueActivity` par-dessus l'écran verrouillé. L'accusé « reçue » part.
5. « J'ai vu » coupe la sonnerie et envoie « vue » ; l'alerte reste affichée avec la carte
   osmdroid, l'adresse approximative (géocodeur d'Android, `AdressesSos.ACTIVE`), Itinéraire,
   Appeler et Appeler le 112.
6. Sans « vue » après 60 s, l'émetteur voit le SMS de secours (lien Google Maps, précision,
   heure ; voir « Lien de position du SMS ») et le 112. SMS direct si l'autorisation SMS est donnée et le contact choisi, sinon l'appli
   SMS s'ouvre avec le texte.
7. Fin de l'alerte : voir la section suivante. Une alerte d'essai s'arrête sans code depuis le
   téléphone de l'émetteur. La fin part au partenaire, dont la sonnerie s'arrête et le son
   d'origine revient.

## Lien de position du SMS

Le SMS de secours donne la position par un lien Google Maps (`TextesSos.lienSms`), par exemple
`https://www.google.com/maps?q=45.757800,4.832000` : presque tous les téléphones l'ouvrent dans
l'appli de cartes ou le navigateur, sans compte. Demande de Yassine du 30/11/2026, à la place de
l'ancien lien OpenStreetMap.

Confidentialité : le SMS n'est pas chiffré et le lien contient les coordonnées en clair. Celui
qui l'ouvre contacte Google, qui apprend donc la position et l'adresse IP de ce téléphone. C'est
un choix assumé de Yassine pour le SMS de secours, où l'essentiel est que le lien s'ouvre partout
du premier coup.

Le reste ne change pas : la carte de l'alerte reste osmdroid avec les tuiles OpenStreetMap, sans
services Google, et « Itinéraire » ouvre l'appli de navigation par une adresse `geo:`, avec la
carte OpenStreetMap du navigateur en repli (`TextesSos.lienCarte`). Le prototype jetable
(`:prototype:sos`) écrit le même lien Google Maps dans son SMS.

« Partager en direct » (validé par Yassine le 30/11/2026) : bouton discret de l'écran de suivi de
l'émetteur, sous la ligne « Ta position est partagée ». Il ouvre l'appli SMS par défaut vers le
numéro du partenaire, sans texte (`ActionsTelephone.partagerEnDirect`). L'émetteur y lance lui-même
le partage de position en temps réel quand son appli le propose (Google Messages) : Android ne
permet pas de le déclencher à sa place. Le bouton ne change rien à l'alerte en cours ; si Google
Messages n'est pas l'appli SMS par défaut, c'est l'appli par défaut qui s'ouvre.

## Une vraie alerte ne s'arrête pas depuis le téléphone de la victime

Demande de Yassine du 30/11/2026 (cahier v1.3, section 6.8, EF-SOS-13 à 16 ; économie extrême : 6.9) : un agresseur peut forcer l'empreinte ou le code du
téléphone, donc aucun geste fait sur le téléphone de l'émetteur ne coupe une vraie alerte.

- **Faux arrêt.** « Arrêter » demande toujours l'empreinte ou le code (ou une confirmation sans
  verrouillage), puis l'écran se ferme. L'alerte et la position continuent : la notification du
  service devient « Cocooning, synchronisation en arrière-plan » (canal `cocooning_synchro`,
  importance minimale, ouvre l'accueil), le bouton de l'accueil redevient le S.O.S normal, l'essai
  reste proposé et ne part pas, le SMS de secours ne se propose plus. Chaque message porte
  `arretDemande` : le partenaire lit « X a touché Arrêter, l'alerte continue en secret ».
  Redéclencher le S.O.S remontre l'alerte. Limite connue : l'icône de localisation d'Android reste
  visible dans la barre d'état.
- **Code d'annulation** (Réglages > S.O.S et étape S.O.S de la configuration guidée). De 6 à 12
  chiffres, ni répétés, ni à la suite, ni une date. Le téléphone ne garde qu'un témoin Argon2id
  (`TemoinSecret`, même coût que la sauvegarde, préfixe propre à cet usage). Le témoin est figé
  dans l'alerte au déclenchement et part dans chaque message (`temoinCode`, chiffré par Signal).
  Le téléphone du partenaire vérifie le code saisi sur ce témoin, puis envoie `Close` ; il la
  renvoie tant que l'émetteur continue d'envoyer. Sans code créé, le partenaire clôt après une
  confirmation (choix A de Yassine).
- **Phrase de sauvegarde** (fausse alerte, partenaire injoignable). Saisie dans Réglages > S.O.S,
  vérifiée sur un témoin retenu à chaque export (`sauvegarde_temoin_phrase`). Le témoin n'apprend
  rien de plus que le fichier exporté, qui est déjà un témoin de la même phrase au même coût : la
  phrase n'est pas affaiblie. Elle programme la fin dans 1 h (choix de Yassine) ; le partenaire
  entend de nouveau la sonnerie et peut « Maintenir l'alerte » (`Maintenue`), après quoi la phrase
  ne sert plus pour cette alerte. La réponse à l'écran est la même qu'une alerte soit en cours ou
  non.
- **Repli.** Sans clôture, l'alerte s'éteint seule au bout de 72 h (choix de Yassine). L'émetteur
  peut couper ce repli dans Réglages > S.O.S ; le choix est figé au déclenchement et transmis
  (`sansRepli`), pour que le partenaire ne la croie pas finie non plus.

## Revenir à une alerte en cours

Demande de Yassine du 30/11/2026 (cahier, section 6.10, EF-SOS-17 et 18) : quitter l'écran de suivi
ne doit jamais faire perdre l'alerte.

- **Carte de l'accueil** (`CartesSosEnCours`, en tête de l'accueil, couleur `sos`). Émetteur : « Ton
  alerte S.O.S est en cours », avec les accusés ; la toucher rouvre `AlerteEmiseActivity`. Le bouton
  « Alerte S.O.S en cours » qui remplace le S.O.S reste aussi. Partenaire : « S.O.S : Alex a besoin
  d'aide » tant que l'alerte reçue n'est ni finie ni close, même après « J'ai vu » ; la toucher
  rouvre `AlerteRecueActivity`.
- **Faux arrêt** (choix A de Yassine du 30/11/2026) : l'accueil reste strictement normal, sans carte
  ni indice. Pour revoir le suivi, on refait le S.O.S (maintien 3 s puis 5 s), ce qui remontre
  l'alerte.
- **Notification qui ne se supprime pas.** Android 13 laisse balayer la notification d'un service au
  premier plan (selon le constructeur), Android 14 et plus toutes les notifications permanentes.
  Chaque notification d'alerte en cours (émise, anodine du faux arrêt, sonnerie, alerte reçue) porte
  une intention de suppression vers `RecepteurNotificationsSos`, qui la remet aussitôt si l'alerte
  dure. Le service la remet aussi à chaque tour (10 s). Une notification retirée par l'appli à la fin
  de l'alerte ne passe pas par là.
- **En tête du volet.** Canal `sos_emission_v2` en importance haute (l'ancien `sos_emission`, en
  importance par défaut, est supprimé), groupe propre pour échapper au regroupement automatique.
  Android 16 QPR2 (API 36.1) et plus : notification promue (`setRequestPromotedOngoing`, permission
  `POST_PROMOTED_NOTIFICATIONS`), en tête du volet avec une pastille « S.O.S » dans la barre d'état.
  Avant : notification colorée en rouge S.O.S. Toucher la notification rouvre le suivi. La
  notification anodine du faux arrêt garde son canal d'importance minimale, sans couleur ni pastille.

## Économie extrême

Batterie à 15 % ou moins, hors charge (`RythmeSos`) :

- émetteur : position toutes les minutes (toutes les 5 min à 5 % ou moins), demande de position
  et verrou du processeur au même rythme, un message au moins toutes les 5 min même immobile ;
  écran de suivi sur fond noir, sans maintien de l'écran allumé, heure rafraîchie toutes les 10 s ;
- partenaire (sa propre batterie) : écran d'alerte noir au lieu de rouge, sans animation
  d'apparition ni carte (adresse et Itinéraire restent), heure rafraîchie toutes les 10 s. La
  sonnerie, elle, ne change pas.

## Réglages > S.O.S

Vérifications du téléphone (déjà là), puis : contact du partenaire choisi dans le carnet
d'Android (choix de Yassine du 30/11/2026, aussi proposé à l'étape S.O.S de la configuration
guidée). Sa clé `LOOKUP_KEY` est retenue ; avec la permission des contacts, le numéro est relu au
démarrage, au retour dans l'appli et à chaque changement du carnet. Il reste sur le téléphone,
dans les préférences chiffrées. Puis SMS direct, alerte d'essai (EF-SOS-10), et « Faire sonner les alertes »,
qui ne se coupe qu'après un avertissement (EF-NTF-07) ; coupée, une alerte arrive en notification
sans son, et l'émetteur reçoit quand même l'accusé « reçue ».

### Réglages du fabricant

Sous les vérifications lisibles, l'assistant (configuration guidée et Réglages > S.O.S) montre
les réglages propres à la marque, détectée par `Build.MANUFACTURER` et `Build.BRAND`
(`ReglagesMarque.kt`) :

| Marque | Lignes |
|---|---|
| OPPO, OnePlus, realme (ColorOS) | Démarrage auto, activité en arrière-plan, verrouillée dans les récentes, écran verrouillé |
| Xiaomi, Redmi, POCO | Démarrage auto, batterie sans restriction, écran verrouillé, verrouillée dans les récentes |
| Huawei, Honor | Lancement d'applis, verrouillée dans les récentes |
| vivo, iQOO | Activité en arrière-plan, verrouillée dans les récentes |
| Toutes, Pixel et Android d'origine compris | Cocooning et Alarmes autorisés dans le Ne pas déranger (ADR 0001) |
| Samsung (One UI) | Aucune : la section ne s'affiche pas (décision de la MOA du 03/12/2026) |

Android ne laisse pas lire ces réglages : chaque ligne a un bouton « Ouvrir », qui essaie l'écran
du fabricant puis retombe sur la fiche de l'appli, une aide « ? » avec le chemin des menus, et une
case « Fait » que l'utilisateur coche. Les cases sont propres au téléphone
(`sos_reglages_marque`, exclu de la sauvegarde d'Android) et comptent dans « 2 réglages à
faire », sans bandeau rouge puisque rien ne les vérifie. L'essai TEST reste la preuve. Les
chemins ColorOS sont à confirmer sur l'OPPO.

Seul ce que les vérifications lisibles ne couvrent pas figure ici. Sur One UI, « Toujours actif
en arrière-plan » met Cocooning en « Non restreinte » : l'appli n'est jamais mise en veille, et
Samsung la masque alors de la liste « Applis jamais en veille ». Les lignes Samsung en plus
(jamais en veille, veille des applis inutilisées) ont donc été retirées.

Depuis le 03/12/2026, Samsung n'affiche plus non plus les deux exceptions Ne pas déranger
(décision de la MOA, ADR 0001) : le canal d'alerte passe le Ne pas déranger dès que l'accès est
donné, et One UI autorise les Alarmes par défaut. Seul l'essai TEST le prouve ; si quelqu'un a
coupé les Alarmes dans le Ne pas déranger de One UI, l'alerte reste muette en Ne pas déranger.

## Essais

| Date | Où | Résultat |
|---|---|---|
| 30/11/2026 | Émulateur Pixel 7 | Contact choisi dans le sélecteur d'Android 17 (accès limité aux contacts choisis) ; numéro changé dans la fiche, mis à jour à l'écran en moins de 3 s. |
| 30/11/2026 | Deux émulateurs (Pixel 7, API 37), serveur local, FCM réel | Appli du récepteur fermée, écran éteint : sonnerie 0,6 s après la fin du compte à rebours, écran plein écran sur l'écran verrouillé, « reçue » chez l'émetteur dans la seconde. Position à 5 m, carte et adresse. « J'ai vu » coupe le son, « vue » arrive. Secours proposé à 60 s, appli SMS ouverte. Arrêt sans code (émulateur sans verrouillage), fin reçue. Alerte d'essai marquée TEST. Reprise de l'alerte après la mise à jour de l'appli. |

Faux arrêt, code d'annulation, phrase, repli et économie extrême (branche
`feature/sos-arret-discret`) : règles couvertes par les tests JVM (`ReglesSosTest`,
`TemoinSecretTest`), appli compilée ; rien d'essayé sur émulateur ni sur vrai téléphone.

Retour à une alerte en cours (branche `fix/sos-retour-en-cours`, 30/11/2026, émulateurs Pixel 7
API 37 et Pixel 6a API 33, réseau coupé, alertes d'essai seulement) : carte de l'accueil chez
l'émetteur (API 37 et 33) et chez le partenaire (API 33), toucher la carte rouvre le suivi ;
notification promue en tête du volet sur API 37, balayée puis remise aussitôt ; sur API 33,
notification rouge sous la proposition de secours, en tête du volet, et Android d'origine ne la
laisse pas balayer. Pas essayé : faux arrêt (impossible sans vraie alerte), balayage sur ColorOS
(OPPO de Alex, Android 13) et One UI, pastille sur le S25+.

Pas encore essayé : vrais téléphones (S25+, OPPO), silencieux et Ne pas déranger dans l'appli
(la logique vient du prototype, essayé sur le S25+), voie ntfy, arrêt par empreinte ou code,
SMS direct, réception coupée, TalkBack, nuit complète.

## Tuile Réglages rapides et widget (EF-SOS-01)

La tuile `TuileSos` et le widget `WidgetSos` n'envoient jamais rien : un toucher ouvre
`RaccourciSosActivity`, qui montre le même `SosButton` que l'accueil (maintien de 3 s, puis 5 s
pour annuler). L'écran s'affiche par-dessus l'écran verrouillé et hors du verrou de l'appli.
Quitter l'écran avant la fin annule. Une alerte montrée rouvre son suivi ; une alerte cachée par
« Arrêter » ne se trahit pas (règles dans `RaccourcisSos`, testées).

Non essayé sur émulateur ni téléphone. Sur l'écran verrouillé, l'alerte part, mais son écran de
suivi (`AlerteEmiseActivity`) n'est pas `showWhenLocked` : il apparaît après le déverrouillage.
