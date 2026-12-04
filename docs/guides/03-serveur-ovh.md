# 2b. Installer le serveur chez un hébergeur (OVHcloud)

Vous louez un petit serveur sur Internet (un **VPS**) et Cocooning s'y installe en une commande. C'est la voie la plus simple : pas de box à régler, pas d'ordinateur à laisser allumé chez vous. L'exemple suit OVHcloud, mais n'importe quel hébergeur qui propose **Debian 12 ou 13** convient (Hetzner, Scaleway, Ionos...).

Vous payez vous-même l'hébergement : le projet Cocooning ne touche rien et ne voit rien.

**Durée** : 30 minutes. **Coût** : le plus petit VPS (quelques euros par mois) et un nom de domaine (environ 10 € par an).

## Ce dont vous avez besoin

- une carte bancaire pour louer le VPS et le domaine ;
- un ordinateur (Windows, Mac ou Linux) pour taper quelques commandes ;
- les deux téléphones Android pour la fin.

## Étape 1. Louer le VPS

1. Allez sur [ovhcloud.com](https://www.ovhcloud.com/fr/vps/) et choisissez le **plus petit VPS**. Cocooning a besoin de 1 Go de mémoire : toutes les offres VPS suffisent.
2. **Système d'exploitation** : choisissez **Debian 13** (ou Debian 12).
3. **Localisation** : un centre de données proche de chez vous (France, par exemple).
4. Validez la commande. Quelques minutes plus tard, OVHcloud vous envoie un e-mail avec :
   - l'**adresse IP** du serveur (quatre nombres, par exemple `51.75.12.34`) ;
   - le **nom d'utilisateur** (souvent `debian`) et un lien pour définir le mot de passe.

Notez l'adresse IP : elle sert à l'étape suivante.

## Étape 2. Le nom de domaine

Le nom de domaine donne une adresse lisible à votre serveur, et permet le HTTPS.

1. Achetez un domaine, par exemple dans l'espace client OVHcloud, rubrique **Noms de domaine** (`dupont-maison.fr`). Si vous en avez déjà un, gardez-le.
2. Ouvrez la **zone DNS** du domaine (OVHcloud : **Web Cloud, Noms de domaine, votre domaine, Zone DNS**).
3. **Ajoutez une entrée** de type **A** :
   - sous-domaine : `cocooning`
   - cible : l'adresse IP du VPS
4. Recommencez avec le sous-domaine `ntfy` et la même adresse IP. (Seulement si vous voulez ntfy : voir le [guide des notifications](04-notifications.md). Dans le doute, créez-le, il ne gêne pas.)

Vous obtenez `cocooning.dupont-maison.fr` et `ntfy.dupont-maison.fr`. Le changement prend de quelques minutes à une heure.

## Étape 3. Se connecter au serveur

Sur votre ordinateur, ouvrez un **terminal** :

- **Windows** : touche Windows, tapez `PowerShell`, Entrée ;
- **Mac** : Launchpad, tapez `Terminal`, Entrée ;
- **Linux** : `Ctrl+Alt+T`.

Tapez (remplacez l'adresse par celle de votre VPS) :

```bash
ssh debian@51.75.12.34
```

À la première connexion, répondez `yes`, puis tapez le mot de passe (rien ne s'affiche pendant la frappe, c'est normal). Vous êtes maintenant **sur le serveur**. Passez en administrateur :

```bash
sudo -i
```

## Étape 4. Télécharger Cocooning

**Sur le serveur**, copiez-collez (clic droit pour coller dans le terminal) :

```bash
cd /root && curl -fLO https://github.com/yassinebolard/Cocooning/releases/latest/download/cocooning-deploiement.tar
```

```bash
tar -xf cocooning-deploiement.tar && cd cocooning-deploiement
```

## Étape 5. Remplir les réglages

```bash
cp debian/debian.conf.example debian/debian.conf && nano debian/debian.conf
```

Un éditeur s'ouvre. Avec les flèches du clavier, remplacez :

- `cocooning.exemple.fr` par votre adresse (`cocooning.dupont-maison.fr`) ;
- `ntfy.exemple.fr` par la vôtre (`ntfy.dupont-maison.fr`), ou effacez-la si vous ne voulez pas de ntfy.

Enregistrez avec `Ctrl+O` puis Entrée, quittez avec `Ctrl+X`.

## Étape 6. Installer

```bash
bash debian/installer.sh
```

Le script travaille seul pendant 5 à 10 minutes : Java, serveur Cocooning, ntfy, HTTPS, pare-feu, sauvegardes. Il se termine par :

```
https://cocooning.dupont-maison.fr/sante répond : le serveur est joignable en HTTPS.
Installation terminée.
```

**Notez les deux lignes** `serveur.adresse=...` et `reveil.ntfy.adresse=...` affichées à la fin : elles servent à [fabriquer votre appli](05-fabriquer-appli.md).

## Étape 7. Vérifier depuis le téléphone

Ouvrez le navigateur du téléphone, en 4G (Wi-Fi coupé), à l'adresse `https://cocooning.dupont-maison.fr/sante`. La page affiche `ok`. Bravo, votre serveur est en ligne ! 🎉

## Étape 8. Activer la sauvegarde chiffrée (recommandé)

Chaque nuit, le serveur peut ranger une copie chiffrée de sa base. **Sur le serveur** :

```bash
cocooning-creer-cle-sauvegarde
```

Une clé qui commence par `AGE-SECRET-KEY-` s'affiche **une seule fois**. Copiez-la dans un gestionnaire de mots de passe (Bitwarden, KeePass...) avant de taper `oui`. Sans elle, personne ne peut relire les sauvegardes, pas même vous. Détails : [mettre à jour et sauvegarder](09-mises-a-jour-sauvegardes.md).

Pensez aussi à l'option **Sauvegarde automatisée** de votre VPS dans l'espace client OVHcloud (payante, quelques euros) : elle copie tout le serveur.

## Étape 9. Après avoir relié vos deux téléphones

Une fois votre espace de couple créé ([guide 6](07-premier-espace.md)), fermez la porte aux inconnus qui trouveraient l'adresse de votre serveur. **Sur le serveur** :

```bash
sed -i 's/creationOuverte = true/creationOuverte = false/' /etc/cocooning/server.conf && systemctl restart cocooning
```

Changer de téléphone ou restaurer une sauvegarde reste possible.

## Si ça ne marche pas

| Ce que vous voyez | Que faire |
|---|---|
| `ne pointe vers rien` | L'entrée A du domaine n'est pas encore active. Attendez 15 minutes et relancez `bash debian/installer.sh`. |
| `ne répond pas encore` à la fin | Le certificat HTTPS n'a pas pu être obtenu. Vérifiez l'entrée A (elle doit donner l'IP du VPS), puis `journalctl -u caddy -n 40 --no-pager`. |
| `Permission denied` | Vous avez oublié `sudo -i` (étape 3). |
| `ssh: connect ... timed out` | L'adresse IP est fausse, ou le VPS n'est pas encore prêt. |
| Autre chose | Voir la [FAQ](10-faq-depannage.md), ou ouvrez une [issue](https://github.com/yassinebolard/Cocooning/issues) en copiant le message d'erreur. |

Suite : [choisir les notifications](04-notifications.md).
