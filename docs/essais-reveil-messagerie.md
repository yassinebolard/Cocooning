# Essais du réveil de la messagerie (FCM et ntfy)

Quand l'appli est fermée, le serveur réveille le téléphone pour qu'il relève sa boîte et affiche
« Nouveau message », sans aucun contenu dans le réveil (ADR 0003, section 8 ; ENF-SEC-07,
ENF-EVO-03). Ce document garde les mesures faites et le protocole de la nuit de test du risque R1.

## Banc d'essai

- Serveur lancé sur le PC (`backend/build/install/cocooning-serveur`), configuration
  `config/server.conf` avec le compte de service Firebase du projet `cocooning-b0ab4`.
- Deux émulateurs Android 17 (API 37) avec Google Play, reliés par `adb reverse tcp:8080 tcp:8080`.
- Mesure : écart entre l'appui sur « Envoyer » chez A et la date de la notification chez B
  (`dumpsys notification`), corrigé du décalage d'horloge de l'émulateur (0,47 s).
- « Appli fermée » : activité quittée puis processus tué par le système (`am kill`), comme quand
  Android récupère la mémoire. Ce n'est pas un arrêt forcé.

**Piège** : deux émulateurs lancés depuis le même AVD (`-read-only`) partagent le même identifiant
Google Play (`DeviceID` de `dumpsys activity service com.google.android.gms/.gcm.GcmService`).
Google ne garde qu'une connexion par identifiant : les messages FCM de B arrivent chez A. Il faut
un second AVD neuf (ici `Pixel_7_B`, même image système) pour le second téléphone. ntfy n'est pas
touché par ce piège.

## Résultats du 29/11/2026

| Voie | Situation | Essais | Réveillé | Délai envoi → notification |
|---|---|---|---|---|
| FCM | Appli fermée, écran allumé | 9 | 9 | 1,9 à 2,3 s |
| FCM | Appli fermée, veille profonde forcée (`deviceidle force-idle`) | 4 | 4 | 1,9 à 2,0 s |
| FCM | Après « Forcer l'arrêt » | 1 | 0 | jamais (Google annule la remise : `result=CANCELLED`) |
| ntfy (ntfy.sh) | Appli fermée, écran allumé | 8 | 8 | environ 0,5 s |
| ntfy (ntfy.sh) | Veille profonde forcée | 4 | 4 | environ 0,5 s |

- FCM : Google remet le message en moins d'une seconde, puis l'appli démarre à froid (environ
  0,6 s), relève, déchiffre et notifie (environ 1,2 s). Le message de priorité haute passe la
  veille profonde sans délai mesurable.
- ntfy : plus rapide car le processus est déjà vivant (service au premier plan et connexion
  ouverte), au prix d'une notification permanente et d'une connexion tenue toute la nuit.
- Fiabilité : aucune perte sur ces essais dans les deux voies. La seule panne de FCM est l'arrêt
  forcé, voulu par Android : l'appli ne reçoit plus rien jusqu'à sa prochaine ouverture.

## Bug corrigé pendant les essais

Si l'envoi de la voie de réveil au serveur échouait (serveur injoignable au démarrage de
l'appli), il n'était refait qu'au démarrage suivant du processus. Avec ntfy, le service au premier
plan garde le processus en vie : le serveur pouvait garder une ancienne voie pendant des jours et
ne plus réveiller le téléphone. Désormais l'appli retient le dernier envoi réussi, le refait à la
relève suivante s'il a échoué, le renvoie s'il a changé ou s'il date de plus d'un jour, et ne le
renvoie plus à chaque réveil FCM (une requête de moins par message reçu appli fermée).

## Nuit de test R1 (à faire sur les vrais téléphones)

Objectif : vérifier qu'un message envoyé en pleine nuit réveille un téléphone posé depuis des
heures, écran éteint, sur batterie.

1. Installer la même version sur les deux téléphones, ouvrir l'onglet Messages une fois.
2. Vérifier la voie retenue côté serveur (colonne `reveil_type` de la table `appareils`) :
   `Fcm` sur le S25+ et l'OPPO.
3. Samsung (One UI) : Paramètres, Batterie, Limites d'utilisation en arrière-plan : Cocooning ne
   doit être ni dans « Applications en veille » ni dans « Applications en veille prolongée »
   (la veille prolongée se comporte comme un arrêt forcé et bloque FCM). Ne jamais toucher
   « Forcer l'arrêt » avant la nuit.
4. OPPO (ColorOS) : autoriser le démarrage automatique et l'activité en arrière-plan pour
   Cocooning, sinon ColorOS peut refuser le démarrage à froid demandé par FCM.
5. Pendant la nuit, envoyer un message toutes les deux heures environ (22 h, 0 h, 2 h, 4 h, 6 h)
   depuis l'autre téléphone ou un script, et noter l'heure d'envoi.
6. Au matin : pour chaque message, heure de la notification (historique des notifications, ou
   `adb logcat -b events | grep notification_enqueue`), et le journal du serveur
   (`Réveil FCM envoyé`).
7. Refaire une nuit avec le téléphone en économie d'énergie, puis une nuit avec ntfy seul (sans
   identifiants Firebase dans `config/cocooning.properties`) pour comparer la batterie consommée.

Critère de réussite proposé : chaque message notifié en moins de 10 s, y compris à 4 h du matin.

## Jeton FCM périmé (constaté le 03/12/2026)

Sur les émulateurs Pixel_7 et Pixel_7_B, plus aucune notification appli fermée : le serveur
journalisait « Jeton FCM inconnu de Google » à chaque message. L'appli gardait un jeton du
30/11, mis en cache par le SDK Firebase, que Google ne connaissait plus (émulateur redémarré
depuis un instantané plus ancien que son dernier état). Le SDK le redonnait tel quel, rien ne
le renouvelait.

Correctif : sur une réponse 404 de FCM, le serveur vide la cible du réveil (la voie reste
« Fcm ») ; la relève suivante de l'appareil porte `reveilPerime = true` ; l'appli jette alors
son jeton (`FirebaseMessaging.deleteToken`), en demande un neuf et le redonne par
`PUT /v1/reveil`. Sans le correctif, on répare un émulateur à la main : arrêter l'appli, déplacer
`shared_prefs/com.google.android.gms.appid.xml`, `no_backup/com.google.android.gms.appid-no-backup`
et `no_backup/PersistedInstallation.*` (par `run-as`), puis relancer l'appli.
