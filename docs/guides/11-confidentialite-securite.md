# Confidentialité et sécurité

Cocooning a été conçu pour qu'**aucun tiers** ne puisse lire votre vie de couple : ni un hébergeur, ni Google, ni le projet Cocooning, ni même la personne qui administre le serveur.

## Le chiffrement de bout en bout

Les messages, photos, vidéos, notes vocales, notes, évènements du calendrier, humeurs, résumés du cycle et positions du S.O.S sont chiffrés **sur le téléphone qui les envoie** et déchiffrés **seulement sur le téléphone qui les reçoit**. Cocooning utilise le protocole Signal, avec la bibliothèque officielle [libsignal](https://github.com/signalapp/libsignal), la même que l'appli Signal.

- Chaque téléphone a ses propres clés, rangées dans sa puce de sécurité (Android Keystore).
- Le **code de sécurité** comparé à la création de l'espace prouve qu'aucun intermédiaire ne s'est glissé entre vous.
- Le serveur ne garde que des enveloppes fermées, effacées une fois relevées (30 jours au plus pour un message jamais relevé).

## Ce que le serveur sait

| Il sait | Il ne sait pas |
|---|---|
| Qu'un espace existe, avec deux téléphones | Vos prénoms (ils sont chiffrés), vos messages, vos notes |
| Quand un message passe, et sa taille | Ce qu'il contient, si c'est un texte, une photo ou une alerte |
| L'adresse IP des téléphones qui se connectent | Votre position (sauf ce que révèle l'adresse IP) |
| L'existence d'une sauvegarde chiffrée et sa taille | Ce qu'elle contient : seule votre phrase de récupération l'ouvre |

## Le suivi du cycle

Les données du cycle (règles, symptômes, humeurs du jour) **ne quittent jamais le téléphone** de la personne suivie : elles sont rangées dans une base chiffrée (SQLCipher). L'appli demande son **accord explicite** avant tout suivi. L'autre ne reçoit qu'un **résumé filtré**, chiffré de bout en bout, et seulement ce qu'elle a choisi de partager : tout est coupé par défaut. Elle peut arrêter le partage, mettre le suivi en pause ou tout effacer à tout moment.

## Sur le téléphone

- Bases de données chiffrées (SQLCipher), clés dans le Keystore.
- **Verrou de l'appli** par code ou empreinte ; les notifications deviennent neutres tant que l'appli est verrouillée.
- Contenu masqué sur l'écran verrouillé (activez aussi **Masquer le contenu** dans les réglages de notification d'Android).
- Aucun traceur, aucune publicité, aucune statistique d'usage.

## Vos droits (RGPD)

Comme vous hébergez vous-mêmes le serveur, **vous êtes responsables de vos propres données** : aucune entreprise ne les traite pour vous. L'appli vous donne directement vos droits, dans **Réglages, Mes données** :

- **voir** ce que gardent le téléphone et le serveur ;
- **exporter** vos données dans un fichier `.zip` lisible ;
- **effacer** le suivi du cycle, ou tout votre compte (sur le téléphone et sur le serveur).

Si vous hébergez Cocooning pour d'autres personnes que vous, vous devenez responsable de traitement au sens du RGPD : informez-les et respectez leurs droits.

## Les services tiers

| Service | Quand | Ce qu'il voit |
|---|---|---|
| Firebase (Google) | Si vous l'activez | Un réveil vide vers un téléphone, sans contenu |
| ntfy | Si vous l'activez, sur **votre** serveur | Rien de plus que votre serveur |
| Klipy (GIF) | Si vous l'activez | Les mots tapés dans la recherche de GIF, et l'adresse de votre serveur |
| OpenStreetMap | Carte du S.O.S | Les tuiles de carte demandées autour de la position |
| Let's Encrypt | Certificat HTTPS | Votre nom de domaine |

## Ce qui reste hors de portée

- Un téléphone déverrouillé entre de mauvaises mains donne accès à l'appli : utilisez le **verrou de l'appli**.
- Un téléphone en silence total ou éteint ne peut pas sonner, aucune appli n'y peut rien : le SMS de secours du S.O.S prend alors le relais.
- Le serveur doit rester à jour : le script active les mises à jour de sécurité automatiques de Debian. Mettez aussi Cocooning à jour quand une version sort.

## Signaler une faille

Merci de **ne pas** ouvrir d'issue publique : suivez [SECURITY.md](../../SECURITY.md).
