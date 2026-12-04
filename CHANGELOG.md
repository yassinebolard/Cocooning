# Journal des versions

Les numéros suivent la forme **X.Y.Z** : X = 1 pour la version publique, Y = version du cahier des charges, Z = correctif. Voir [docs/guides/12-signer-publier.md](docs/guides/12-signer-publier.md).

## [1.0.0] - 2026-12-04

Première version publique. 🎉

### Dans l'appli

- Messagerie chiffrée de bout en bout (protocole Signal) : texte, notes vocales avec leur texte tiré sur le téléphone, photos, vidéos, GIF, réactions, réponses, modification et suppression.
- Suivi du cycle sur le téléphone de la personne suivie, avec accord explicite, résumé partagé au choix, mode projet bébé et pause.
- Notifications réglables une par une, contenu masqué sur l'écran verrouillé.
- Bouton S.O.S : appui long de 3 secondes, 5 secondes pour annuler, alarme plein écran avec la position chez l'autre, SMS de secours, alerte d'essai, journal des alertes.
- Notes partagées : listes, dessins, images, notes vocales, dossiers, corbeille, notes verrouillées.
- Calendrier commun dans l'agenda du téléphone, import et export `.ics`.
- Verrou de l'appli par code ou empreinte.
- Sauvegarde chiffrée par phrase de récupération, transfert vers un nouveau téléphone par code QR.
- Mes données : voir, exporter, effacer (RGPD).
- Fonctionne avec ou sans services Google (Firebase ou ntfy).
- Android 11 ou plus récent.

### Côté serveur

- Serveur Ktor léger (1 Go de mémoire), base SQLite, médias chiffrés.
- Installation en une commande sur Debian 12 ou 13 (serveur loué ou mini-PC), avec HTTPS automatique (Caddy) et pare-feu.
- Installation sur Proxmox (conteneur LXC) pour les utilisateurs avancés.
- Sauvegarde quotidienne chiffrée (age).

### Pour tous les couples

- Les rôles du suivi du cycle sont encore liés à « une femme » et « un homme » : des rôles neutres sont prévus.
