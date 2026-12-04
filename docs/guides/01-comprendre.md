# 1. Comprendre comment Cocooning fonctionne

Avant d'installer quoi que ce soit, voici l'idée en cinq minutes.

## Trois pièces

```mermaid
flowchart LR
    A[📱 Votre téléphone] <--> S[🖥️ Votre serveur]
    B[📱 Le téléphone de l'autre] <--> S
```

1. **Deux téléphones Android**, un par personne, avec l'appli Cocooning.
2. **Un serveur**, qui sert de boîte aux lettres : il garde les messages chiffrés jusqu'à ce que l'autre téléphone les relève.
3. **Un service de réveil** (Firebase ou ntfy), qui tape sur l'épaule du téléphone quand un message arrive, même appli fermée. Il ne transporte aucun contenu.

Il n'existe pas de « serveur Cocooning central » : chaque couple a le sien. C'est ce qui garantit que personne d'autre ne garde vos données.

## Qui voit quoi

| Donnée | Où elle vit | Qui peut la lire |
|---|---|---|
| Messages, photos, vidéos, notes vocales | Chiffrés sur les téléphones, transportés par le serveur | Vous deux seulement |
| Notes et calendrier partagés | Chiffrés, synchronisés par le serveur | Vous deux seulement |
| Suivi du cycle | Sur le téléphone de la personne suivie, jamais sur le serveur | Elle, plus le résumé qu'elle choisit de partager |
| Position lors d'un S.O.S | Chiffrée, envoyée seulement pendant l'alerte | L'autre personne |
| Ce que le serveur connaît | Des numéros d'appareils, des dates, des tailles de fichiers | Vous, en tant que propriétaire du serveur |

## Le parcours complet

```mermaid
flowchart TB
    S1[Installer le serveur] --> S2[Choisir Firebase ou ntfy]
    S2 --> S3[Fabriquer l'appli avec l'adresse du serveur]
    S3 --> S4[Installer l'appli sur les deux téléphones]
    S4 --> S5[Créer l'espace sur un téléphone]
    S5 --> S6[Scanner le code sur l'autre]
    S6 --> S7[🎉 Premier message]
```

## Combien ça coûte

| Poste | Prix |
|---|---|
| L'appli et le serveur Cocooning | Gratuits (logiciel libre) |
| Un nom de domaine | Environ 10 € par an |
| Un serveur loué (VPS) | Quelques euros par mois. Ou 0 € si vous avez déjà un ordinateur allumé en permanence à la maison |
| Firebase ou ntfy | Gratuits |
| GitHub (pour fabriquer l'appli) | Gratuit |

## Et si je bloque ?

Chaque guide finit par une partie « Si ça ne marche pas ». Il y a aussi la [FAQ](10-faq-depannage.md). Et vous pouvez poser une question dans les [issues du projet](https://github.com/yassinebolard/Cocooning/issues) : expliquez ce que vous avez fait, ce que vous voyez, et ne collez jamais de mot de passe ni de clé.

Suite : installer le serveur [chez un hébergeur](03-serveur-ovh.md) ou [à la maison](02-serveur-maison.md).
