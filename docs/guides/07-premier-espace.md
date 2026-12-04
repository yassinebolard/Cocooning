# 6. Créer votre espace de couple et inviter l'autre

L'**espace** est votre coin à deux sur le serveur. L'un le crée, l'autre le rejoint avec un code. Pas d'e-mail, pas de mot de passe : chaque téléphone reçoit sa propre clé secrète.

Ayez les **deux téléphones** sous la main, avec l'appli installée et Internet.

## Sur le premier téléphone : créer l'espace

1. Ouvrez Cocooning. Faites défiler la présentation, puis **C'est parti**.
2. **Faisons connaissance** : votre prénom (l'autre le verra), et « Une femme » ou « Un homme ». Ce choix règle le suivi du cycle (voir l'encadré plus bas). **Continuer**.
3. **Relier vos téléphones** : touchez **Créer notre espace**.
4. **Donne ce code à ton partenaire** : un code QR et un code de 8 lettres s'affichent. Ils sont valables **24 heures, une seule fois**. Laissez cet écran ouvert.

## Sur le second téléphone : rejoindre

1. Ouvrez Cocooning, présentation, **C'est parti**, prénom, **Continuer**.
2. **Relier vos téléphones** : touchez **J'ai reçu un code**.
3. **Scanner le QR code** et visez l'écran du premier téléphone. Ou tapez le code de 8 lettres, puis **Rejoindre**.
4. Les deux téléphones affichent « Vous êtes reliés ». 🎉

## Vérifier que c'est bien vous

Cocooning propose de **comparer un code de sécurité** sur les deux écrans (**Comparer le code**). S'ils sont identiques, personne ne s'est glissé entre vous. Ça prend dix secondes, faites-le.

## Les étapes suivantes de l'accueil

- **Rester au courant** : autorisez les notifications.
- **Protéger tes données** : créez votre **sauvegarde** avec une **phrase de récupération** (20 caractères au moins). C'est elle qui vous permettra de tout retrouver sur un nouveau téléphone. Notez-la sur papier ou dans un gestionnaire de mots de passe : personne, pas même le propriétaire du serveur, ne peut la retrouver pour vous.
- Les réglages proposés par l'appli pour votre marque de téléphone (batterie, notifications, S.O.S) : suivez-les jusqu'au bout.

## Fermer la porte derrière vous

Une fois vos deux téléphones reliés, empêchez la création d'autres espaces sur votre serveur. **Sur le serveur** :

```bash
sed -i 's/creationOuverte = true/creationOuverte = false/' /etc/cocooning/server.conf && systemctl restart cocooning
```

(Sur un Proxmox, faites-le dans le conteneur : `pct enter` puis la même commande.)

## Essayer le S.O.S sans faire peur

Dans les réglages du S.O.S, utilisez l'**alerte d'essai** : l'autre la reçoit marquée **TEST**. Prévenez-le quand même avant !

> **À propos de « Une femme » / « Un homme »** : dans la 1.0.0, le suivi du cycle est proposé à la personne qui a choisi « Une femme », et son résumé partagé (phase, prochaines règles, selon ce qu'elle accepte) part vers celle qui a choisi « Un homme ». Pour un couple de même sexe, tout le reste de l'appli marche normalement. Des rôles neutres sont prévus dans une prochaine version.

## Si ça ne marche pas

| Ce que vous voyez | Que faire |
|---|---|
| « Ce code a expiré » | Sur le premier téléphone, touchez **Nouveau code**. |
| Le serveur est injoignable | Vérifiez `https://cocooning.votre-domaine.fr/sante` dans le navigateur du téléphone. S'il affiche `ok`, l'appli a peut-être été fabriquée avec une autre adresse : refabriquez-la. |
| La création est refusée | `creationOuverte` est déjà à `false` sur le serveur : remettez-le à `true` le temps de créer l'espace. |

Bienvenue dans votre cocon ! 💜
