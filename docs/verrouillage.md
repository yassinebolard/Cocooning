# Verrouillage de l'appli

Exigences : EF-CPT-01 (déverrouillage par biométrie ou code dans l'appli), EF-CPT-07 (verrou après
inactivité, 5 min par défaut), ENF-SEC-02 et 04, ENF-SEC-10 (MASVS L2). Module `:feature:verrou`.

## Ce que fait le verrou

- Il ne couvre que l'écran principal (`MainActivity`). L'alerte reçue (`AlerteRecueActivity`),
  l'alerte envoyée (`AlerteEmiseActivity`), leurs notifications et le service de sonnerie sont
  d'autres activités et services : le verrou ne les touche jamais.
- L'écran du verrou garde le bouton S.O.S (`ui/SosDuVerrou.kt`), avec les mêmes règles que
  l'accueil : une alerte montrée rouvre son suivi, une alerte cachée par « Arrêter » ne se trahit
  pas (arrêt discret, cahier 6.8). L'écran du verrou est le même avec ou sans alerte en cours.
- Actif dès qu'un code existe.
- Tant qu'il demande le code, les notifications (messages, humeur, cycle, notes, rappels) ne
  montrent que leur version neutre, « Nouveau message », même téléphone déverrouillé
  (`NotificationsVerrou.appliVerrouillee`, voir `docs/notifications.md`). Le S.O.S n'est pas concerné.
- Verrou après le délai choisi (30 s, 1 min, 5 min, 15 min, 30 min, 1 h) sans geste au premier plan
  ou en arrière-plan, et toujours après un redémarrage du téléphone. « Redémarrage » : seulement
  après un redémarrage, jamais par inactivité (demande de Yassine du 30/11/2026).
- Appli fermée par Android en arrière-plan (fréquent sous ColorOS) : rouverte avant la fin du
  délai, elle ne demande pas le code. Le départ est retenu (`quitteLe`, horloge monotone, et
  `demarrage`, `Settings.Global.BOOT_COUNT`) ; sans trace, ou si le téléphone a redémarré, elle
  démarre verrouillée. Horloge monotone (`elapsedRealtime`) : changer l'heure n'y fait rien. Clavier
  ouvert compté comme une activité (la frappe ne passe pas par `onUserInteraction`). Pas de
  « immédiat » : choisir une photo ou un contact ferait retomber sur le verrou.
- Pendant le verrou, l'appli sort de la composition (`SaveableStateHolder`) : aucune fenêtre ni
  texte dessous, rien pour TalkBack ; écran, pile et brouillons reviennent tels quels.
- Aperçu des applis récentes masqué quand le verrou est actif (`setRecentsScreenshotEnabled`,
  Android 13 et plus). Le blocage des captures (FLAG_SECURE, ENF-SEC-08) est décrit dans `captures.md`.

## Code

- 4 à 12 chiffres (choix de Yassine du 30/11/2026). À partir de 6 chiffres, mêmes refus que le
  code d'annulation du S.O.S (`CodeAnnulation.refus`) ; à 4 ou 5, chiffres tous pareils et suites
  refusés (`RegleVerrou.refusCode`). Jamais identique au code d'annulation, qui doit rester secret.
- Gardé sous forme de témoin Argon2id (`TemoinSecret.Usage.CodeVerrou`, 19 Mio, 2 passes, minimum
  OWASP) dans les préférences chiffrées (clé `verrou_reglages`). Il suit donc la sauvegarde EF-CPT-08.
- Pavé dessiné par l'appli, pas le clavier du téléphone.
- 5 erreurs libres, puis 30 s, 1 min, 5 min, puis 15 min d'attente à chaque erreur. L'erreur est
  comptée avant le calcul : tuer l'appli pendant la vérification ne donne pas d'essai gratuit. Une
  heure murale qui recule relance l'attente entière. Jamais d'effacement des données.
- Couper le verrou ou changer le code demande le code actuel.
- Code oublié : la phrase de sauvegarde (témoin retenu à l'export) permet d'en choisir un autre,
  avec les mêmes limites d'essais. L'empreinte est alors coupée. Sans export, seule une
  réinstallation débloque.

## Empreinte

- Biométrie forte seulement (`BIOMETRIC_STRONG`), invite du système (`android.hardware.biometrics`,
  comme l'arrêt d'une alerte).
- Liée au Keystore (`CleBiometrie`, alias `cocooning_verrou_biometrie`) : clé AES à
  authentification par opération ; l'appli ne s'ouvre que si le chiffrement passé par l'invite
  réussit (MASVS-AUTH-2).
- Une empreinte ajoutée au téléphone invalide la clé : l'empreinte est coupée dans Cocooning
  jusqu'au prochain code. Après une restauration sur un autre téléphone, la clé n'existe pas :
  l'empreinte est à réactiver, le code marche.
- Repli : le pavé reste toujours à l'écran. L'invite s'ouvre seule une fois par verrouillage ;
  annulée, refusée ou indisponible, on tape le code.

## Où régler

- Réglages > Verrouillage.
- Configuration guidée : étape « Verrouillage » après le S.O.S (passable).

## Pas encore fait

- Écran du verrou dans la fiche du design système ; icônes `Empreinte` et `Effacer` ajoutées à
  `CocoIcons`, à reporter dans l'artifact du design système.
- Cahier des charges : préciser EF-CPT-07 (délais proposés, attentes, code oublié, S.O.S sur le verrou).
