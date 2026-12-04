# FAQ et dépannage

## Questions fréquentes

**Pourquoi n'y a-t-il pas d'appli à télécharger directement ?**
L'adresse de votre serveur et vos réglages de notifications sont écrits dans l'appli à sa fabrication. Une appli « toute faite » ne connaîtrait pas votre serveur. Le [guide 4](05-fabriquer-appli.md) vous fait fabriquer la vôtre en quelques clics sur GitHub.

**Et le Play Store ?**
Cocooning n'y est pas : chaque couple a son propre serveur, donc sa propre appli. Installer un APK est sans danger quand il vient de vous ([guide 5](06-installer-android.md)).

**Quelle version d'Android faut-il ?**
Android 11 ou plus récent, sur un téléphone 64 bits. Voir [comment vérifier](06-installer-android.md#trouver-sa-version-dandroid).

**Ça marche sur iPhone ?**
Non, pas pour l'instant.

**Et sans les services Google (/e/OS, GrapheneOS, Fairphone) ?**
Oui : choisissez ntfy pour les notifications ([guide 3](04-notifications.md)). La carte du S.O.S utilise OpenStreetMap, sans Google.

**Peut-on être plus de deux ?**
Pas dans la 1.0.0 : un espace réunit deux personnes. Une version famille est envisagée.

**Peut-on être un couple de même sexe ?**
Oui. Toute l'appli marche ; seul le partage du suivi du cycle suppose encore « une femme » et « un homme ». Des rôles neutres sont prévus. Voir le [README](../../README.md#pour-tous-les-couples).

**Le propriétaire du serveur peut-il lire nos messages ?**
Non. Les messages, notes, calendrier, photos et positions sont chiffrés sur les téléphones. Le serveur voit seulement des tailles, des dates et des numéros d'appareils. Voir [confidentialité et sécurité](11-confidentialite-securite.md).

**Plusieurs couples peuvent-ils partager un serveur ?**
Techniquement oui, mais nous le déconseillons : chaque couple devrait avoir le sien, ou faire pleinement confiance à la personne qui l'administre.

**Combien de place prennent les médias ?**
Photos et vidéos sont effacées du serveur 30 jours après avoir été reçues (90 jours au plus). Les réglages sont dans `/etc/cocooning/server.conf`, bloc `medias`.

**J'ai perdu ma phrase de récupération.**
Personne ne peut la retrouver. Tant que vos téléphones marchent, créez-en une nouvelle (Réglages, Sauvegarde). Sans téléphone ni phrase, les données sont perdues : c'est le prix d'un vrai chiffrement.

**J'ai perdu ma clé de signature.**
Créez-en une nouvelle ([guide 4](05-fabriquer-appli.md#étape-2-créer-votre-clé-de-signature-une-seule-fois)), faites une sauvegarde dans l'appli, désinstallez l'ancienne appli, installez la nouvelle et restaurez avec votre phrase.

## Dépannage

| Problème | Piste |
|---|---|
| Les messages arrivent en retard, appli fermée | Le réveil ne passe pas. Vérifiez les réglages de batterie de la marque (l'appli les propose), puis Firebase ou ntfy ([guide 3](04-notifications.md)). Sur le serveur : `journalctl -u cocooning -n 50 --no-pager`. |
| L'alerte S.O.S ne sonne pas en silencieux | Autorisez Cocooning dans **Ne pas déranger** (exception Alarmes et Cocooning) et l'**affichage plein écran**. Faites une alerte d'essai. |
| « Serveur injoignable » | Dans le navigateur du téléphone : `https://cocooning.votre-domaine.fr/sante` doit afficher `ok`. Sinon, voir plus bas. |
| `/sante` ne répond pas | **Sur le serveur** : `systemctl status cocooning caddy --no-pager`. Puis `curl http://127.0.0.1:8080/sante` : si `ok`, le souci est HTTPS ou le domaine (`journalctl -u caddy -n 40 --no-pager`). |
| Erreur de certificat | L'entrée A du domaine doit pointer vers le serveur, et les ports 80 et 443 doivent être ouverts (box ou pare-feu de l'hébergeur). |
| Le serveur s'arrête tout seul | Mémoire trop juste : `free -m`. Il faut 1 Go de mémoire au moins. |
| Plus de place | `df -h /var/lib/cocooning`. Agrandissez le disque, ou baissez `medias.conservationApresReception`. |
| La fabrication GitHub échoue | Cliquez sur l'étape en rouge : un secret manque ou est mal copié (souvent `SIGNATURE_CLE_BASE64` coupé). |
| « Application non installée » à la mise à jour | Le nouvel APK n'est pas signé avec la même clé. Utilisez la clé d'origine. |
| Oppo, Realme, OnePlus : notifications muettes | Réglages, Batterie, Cocooning : **Autoriser l'activité en arrière-plan** et **Autoriser le démarrage automatique**. |
| Samsung : appli endormie | Réglages, Batterie, **Limites d'utilisation en arrière-plan** : retirez Cocooning des applis en veille, ajoutez-la aux **applis jamais en veille**. |

Toujours bloqué ? Ouvrez une [issue](https://github.com/yassinebolard/Cocooning/issues/new/choose) avec votre modèle de téléphone, sa version d'Android, ce que vous avez fait et le message exact. **Ne collez jamais** de clé, de mot de passe, de phrase de récupération ni l'adresse de votre serveur.
