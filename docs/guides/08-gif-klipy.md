# Activer les GIF avec Klipy (facultatif)

Dans la messagerie, le bouton GIF cherche des images animées. La recherche passe **par votre serveur** : le fournisseur de GIF ne voit que les mots tapés et l'adresse de votre serveur, jamais vos téléphones ni vos messages. Sans clé, le bouton GIF est simplement absent de la recherche ; tout le reste marche.

Cocooning utilise [Klipy](https://klipy.com), gratuit pour un usage comme le vôtre.

## Étape 1. Obtenir une clé

1. Créez un compte sur [klipy.com](https://klipy.com) (espace développeurs, « API keys »).
2. Créez une clé pour une application, nommée par exemple `cocooning-maison`.
3. Copiez la clé. **C'est un secret** : ne la publiez pas.

## Étape 2. La donner au serveur

**Sur le serveur** (`ssh`, puis `sudo -i`) :

```bash
nano /etc/cocooning/server.conf
```

Descendez jusqu'au bloc `gifs` et remplacez la ligne `cle = ""` (la première des deux) par votre clé :

```
  gifs {
    cle = "VOTRE_CLE_KLIPY"
```

Enregistrez (`Ctrl+O`, Entrée, `Ctrl+X`), puis :

```bash
systemctl restart cocooning
```

Pour plus de discrétion, vous pouvez aussi donner la clé par une variable d'environnement (`COCOONING_GIFS_CLE`) du service systemd, au lieu de l'écrire dans le fichier : voir les commentaires de [`config/server.conf.example`](../../config/server.conf.example).

## Étape 3. Essayer

Dans la messagerie, touchez le bouton GIF et tapez « coucou ». Des GIF s'affichent.

## Si ça ne marche pas

`journalctl -u cocooning -n 30 --no-pager` sur le serveur : une erreur 401 ou 403 de Klipy veut dire que la clé est fausse ou désactivée.
