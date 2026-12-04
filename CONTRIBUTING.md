# Contribuer à Cocooning

Merci de vouloir aider ! 💜 Toutes les contributions comptent : un retour d'essai, une faute de frappe, une traduction, une idée, du code.

## Avant de commencer

- Lisez le [code de conduite](CODE_OF_CONDUCT.md).
- Une **faille de sécurité** ne se signale jamais dans une issue publique : voir [SECURITY.md](SECURITY.md).
- Le projet avance sans date limite, avec une méthode en V : les grosses fonctions passent d'abord par une discussion (issue « Idée »), avant le code.

## Signaler un problème

Ouvrez une [issue](../../issues/new/choose) avec le modèle « Problème ». Indiquez votre modèle de téléphone, sa version d'Android, la version de Cocooning, ce que vous avez fait et ce que vous voyez. **Ne collez jamais** de clé, de mot de passe, de phrase de récupération, ni l'adresse de votre serveur.

## Proposer une idée

Ouvrez une issue avec le modèle « Idée ». Expliquez le besoin avant la solution : « quand je fais ceci, il me manque cela ».

## Proposer du code

1. Faites une copie (fork) du dépôt et créez une branche au nom clair : `feature/ma-fonction` ou `fix/mon-correctif`.
2. Préparez votre environnement : [Android Studio](https://developer.android.com/studio), puis copiez `config/cocooning.properties.example` en `config/cocooning.properties` (ignoré par Git). Pour essayer avec un serveur sur votre ordinateur : `./gradlew :backend:run`, et `adb reverse tcp:8080 tcp:8080` pour le téléphone.
3. Vérifiez avant d'envoyer :

```bash
./gradlew assembleDebug testDebugUnitTest lint :core:protocole:test :backend:test
```

4. Ouvrez une pull request vers `main` en remplissant le modèle. La CI compile, teste, analyse et cherche des secrets.

## Les règles du code

- **Langue** : le code, les commentaires et les textes de l'appli sont en français.
- **Architecture** : un module par fonction (`feature/...`), les briques communes dans `core/...`. Kotlin, Jetpack Compose, Navigation 3, Room. Les décisions importantes sont dans [docs/adr](docs/adr).
- **Configuration** : un seul fichier de réglages par composant (`config/*.example`). Aucun secret, aucune adresse réelle dans le dépôt.
- **Interface** : peu de texte, libellés courts, icônes et gestes. Accessibilité : contrastes AA, TalkBack, texte agrandi à 200 %.
- **Vie privée** : rien ne part du téléphone en clair. Toute nouvelle donnée envoyée au serveur passe par le chiffrement de bout en bout.
- **Inclusivité** : pas de nouveau texte ni de nouvelle règle qui suppose un couple homme-femme.
- **Tests** : toute logique nouvelle vient avec ses tests unitaires.

## Licence

En proposant du code, vous acceptez qu'il soit publié sous la licence du projet, [GNU AGPL-3.0](LICENSE).
