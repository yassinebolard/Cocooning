# Sécurité

Cocooning protège des données très personnelles (messages, santé, position en cas de danger). Merci de nous aider à le garder sûr.

## Signaler une faille

**N'ouvrez pas d'issue publique.** Utilisez le signalement privé de GitHub :

1. Onglet **Security** du dépôt.
2. **Report a vulnerability**.
3. Décrivez la faille, comment la reproduire, et son effet possible.

Vous recevrez une première réponse sous 7 jours. Nous vous tiendrons au courant de la correction et vous citerons dans les notes de version si vous le souhaitez.

Merci de ne pas exploiter la faille au-delà de ce qui est nécessaire pour la démontrer, et de ne jamais toucher aux données d'autres personnes.

## Versions suivies

| Version | Corrections de sécurité |
|---|---|
| Dernière version 1.Y.Z | ✅ |
| Versions plus anciennes | ❌ Mettez à jour |

## Ce qui entre dans le champ

- L'appli Android (`app/`, `core/`, `feature/`).
- Le serveur (`backend/`) et ses scripts d'installation (`deploiement/`).
- Le chiffrement et le protocole (`core/chiffrement`, `core/protocole`).

Les failles de libsignal, Android, ntfy, Caddy ou Debian se signalent à leurs auteurs.

## Si vous hébergez Cocooning

- Gardez le serveur à jour ([guide](docs/guides/09-mises-a-jour-sauvegardes.md)).
- Mettez `creationOuverte = false` une fois vos téléphones reliés.
- Ne partagez jamais la clé Firebase du serveur, la clé Klipy, la clé de signature de l'appli ni la clé de sauvegarde `AGE-SECRET-KEY`.
