# Déployer le serveur Cocooning sur le Proxmox

Ce guide installe le serveur Cocooning (Ktor) et ntfy dans un conteneur LXC Debian 13 sur le
Proxmox (Lenovo M720q), derrière Nginx Proxy Manager et Cloudflare. Cahier des charges,
section 9.3. Compter une heure la première fois.

Chaque bloc de commandes indique où le taper : **sur le PC** (PowerShell, dans
`C:\Cocooning`), **sur le Proxmox** (le Shell de l'hôte) ou **dans le conteneur**.

## Ce que l'on obtient

```
Téléphone ──https──> Cloudflare (proxy) ──> box (ports 80/443) ──> Nginx Proxy Manager
                                                                        │ http, réseau local
                                                                        ▼
                                          Conteneur LXC « cocooning » (Debian 13, non privilégié)
                                            ├─ serveur Cocooning, port 8080 (service cocooning)
                                            ├─ ntfy, port 2586 (service ntfy)
                                            └─ /var/lib/cocooning : disque de 60 Go (base + médias)
```

- 1 vCPU, 1 Go de RAM, 512 Mo de swap, disque système de 8 Go, disque de données de 60 Go.
- Pas de Docker. Pas de SSH dans le conteneur : on y entre depuis l'hôte avec `pct enter`.
- Le pare-feu du conteneur n'accepte les ports 8080 et 2586 que depuis Nginx Proxy Manager.
- Mises à jour de sécurité Debian automatiques.
- Tous les réglages du serveur sont dans un seul fichier : `/etc/cocooning/server.conf`
  (ntfy : `/etc/ntfy/server.yml`, sauvegarde : `/etc/cocooning/sauvegarde.conf`, conteneur :
  `lxc.conf` sur l'hôte).

## Les fichiers du dépôt

| Fichier | Rôle |
|---|---|
| `deploiement/lxc.conf.example` | Modèle des paramètres du conteneur (numéro, adresse IP, domaines). |
| `deploiement/proxmox/creer-conteneur.sh` | Sur l'hôte : crée le conteneur, puis lance le déploiement. |
| `deploiement/proxmox/deployer.sh` | Sur l'hôte : installe ou met à jour le serveur et ntfy dans le conteneur. |
| `deploiement/proxmox/ajouter-cle-firebase.sh` | Sur l'hôte : pose la clé Firebase dans le conteneur. |
| `deploiement/conteneur/installer.sh` | Dans le conteneur : Java, utilisateur, service systemd, pare-feu. |
| `deploiement/conteneur/installer-ntfy.sh` | Dans le conteneur : ntfy, son compte et son jeton. |
| `deploiement/conteneur/cocooning.service` | Le service systemd du serveur. |
| `deploiement/conteneur/sauvegarder.sh` et voisins | Export chiffré quotidien et restauration. |
| `deploiement/npm/*.conf` | Réglages à coller dans Nginx Proxy Manager. |
| `config/server.conf.example` | Modèle commenté de la configuration du serveur. |

## 1. Avant de commencer

Il faut :

- l'interface web du Proxmox et le mot de passe root de l'hôte ;
- Nginx Proxy Manager qui tourne déjà, avec les ports 80 et 443 de la box redirigés vers lui ;
- le domaine géré par Cloudflare ;
- la clé du compte de service Firebase (`config\firebase-compte-service.json` sur le PC).

Choisir les valeurs suivantes, elles serviront dans `lxc.conf` :

| Valeur | Comment la trouver | Exemple |
|---|---|---|
| Numéro du conteneur | Sur le Proxmox : `pct list` et `qm list`, prendre un numéro libre | `120` |
| Stockage des disques | Sur le Proxmox : `pvesm status`, prendre le `lvmthin` ou `zfspool` | `local-lvm` |
| Pont réseau | Sur le Proxmox : `ip -br link \| grep vmbr` | `vmbr0` |
| Adresse IP du conteneur | Une adresse libre du réseau local, hors de la plage DHCP de la box | `192.168.1.20/24` |
| Passerelle | L'adresse de la box | `192.168.1.1` |
| Adresse de Nginx Proxy Manager | L'adresse locale de la machine qui le fait tourner | `192.168.1.40` |
| Domaine du serveur | Sous-domaine chez Cloudflare | `cocooning.exemple.fr` |
| Domaine de ntfy | Sous-domaine chez Cloudflare | `ntfy.exemple.fr` |

Dans la suite, remplacer `192.168.1.10` par l'adresse du Proxmox, `120` par le numéro du
conteneur, et les domaines par les vrais.

## 2. Préparer le paquet sur le PC

**Sur le PC**, dans PowerShell, depuis `C:\Cocooning` :

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
```

```powershell
.\gradlew :backend:paquetDeploiement
```

Le paquet est `backend\build\deploiement\cocooning-deploiement.tar` (serveur, scripts et modèle
de configuration). Le copier sur le Proxmox avec la clé Firebase (mot de passe root de l'hôte
demandé à chaque fois) :

```powershell
scp backend\build\deploiement\cocooning-deploiement.tar root@192.168.1.10:/root/
```

```powershell
scp config\firebase-compte-service.json root@192.168.1.10:/root/
```

## 3. Créer le conteneur

Ouvrir le Shell de l'hôte : interface web du Proxmox, cliquer sur le nom du serveur (sous
Datacenter), puis **Shell** (en haut à droite). **Sur le Proxmox** :

```bash
cd /root && tar -xf cocooning-deploiement.tar && cd cocooning-deploiement
```

```bash
cp lxc.conf.example lxc.conf && nano lxc.conf
```

Remplir les valeurs choisies à l'étape 1. Dans nano : `Ctrl+O` puis Entrée pour enregistrer,
`Ctrl+X` pour quitter. Puis :

```bash
bash proxmox/creer-conteneur.sh
```

Le script télécharge le modèle Debian 13, crée le conteneur, le démarre, installe Java, le
serveur, ntfy, le pare-feu et les outils de sauvegarde. Il finit par :

```
Le serveur Cocooning répond dans le conteneur 120.
```

En cas d'erreur, le message dit quoi corriger (le plus souvent une valeur de `lxc.conf`). Si le
conteneur a déjà été créé, ne pas relancer ce script : corriger puis lancer
`bash proxmox/deployer.sh`.

## 4. Poser la clé Firebase

**Sur le Proxmox**, toujours dans `/root/cocooning-deploiement` :

```bash
bash proxmox/ajouter-cle-firebase.sh /root/firebase-compte-service.json
```

```bash
shred -u /root/firebase-compte-service.json
```

La clé est maintenant dans `/etc/cocooning/firebase-compte-service.json`, lisible par le seul
service, et déclarée dans `/etc/cocooning/server.conf`.

## 5. Vérifier dans le conteneur

**Sur le Proxmox** :

```bash
pct exec 120 -- curl -s http://127.0.0.1:8080/sante
```

Réponse attendue : `ok`. Le journal du serveur :

```bash
pct exec 120 -- journalctl -u cocooning -n 30 --no-pager
```

On doit y lire `configuration /etc/cocooning/server.conf ; écoute sur 0.0.0.0:8080`. Pour ntfy :

```bash
pct exec 120 -- curl -s http://127.0.0.1:2586/v1/health
```

Réponse attendue : `{"healthy":true}`.

## 6. Cloudflare

Dans le tableau de bord Cloudflare, choisir le domaine.

1. **DNS, Records, Add record** : type `A`, nom `cocooning`, adresse IPv4 publique de la box,
   **Proxy status : Proxied** (nuage orange). Recommencer avec le nom `ntfy`.
   Si l'adresse publique de la box change de temps en temps, il faut un outil de DNS dynamique
   (par exemple celui de la box, s'il gère Cloudflare) : sinon le serveur devient injoignable au
   prochain changement.
2. **SSL/TLS, Overview** : mode **Full (strict)**.
3. **SSL/TLS, Edge Certificates** : **Always Use HTTPS** activé, **Minimum TLS Version** 1.2.
4. **Network** : **WebSockets** activé (c'est le réglage par défaut).
5. **Security, Bots** : laisser **Bot Fight Mode** désactivé, il bloque les applis qui ne sont
   pas des navigateurs.
6. **Rules, Configuration Rules, Create rule** : nom `Cocooning API`, condition « Hostname is in »
   `cocooning.exemple.fr` et `ntfy.exemple.fr` ; réglages **Browser Integrity Check : Off** et
   **Security Level : Essentially Off** (l'appli n'est pas un navigateur ; l'accès est protégé
   par ses propres clés). Deploy.
7. **Caching, Cache Rules, Create rule** : même condition, **Bypass cache**. Deploy.
8. **My Profile, API Tokens, Create Token**, modèle **Edit zone DNS**, limité à ce domaine.
   Copier le jeton : il sert à Nginx Proxy Manager pour obtenir les certificats (étape 7).

La limite de 100 Mo par requête du forfait gratuit ne gêne pas : l'appli envoie les médias en
morceaux de 8 Mo. Cloudflare coupe une connexion muette après 100 s ; le serveur envoie un ping
toutes les 30 s et ntfy une ligne de vie toutes les 45 s.

## 7. Nginx Proxy Manager

### Certificat

**SSL Certificates, Add SSL Certificate, Let's Encrypt** :

- Domain Names : `cocooning.exemple.fr` et `ntfy.exemple.fr` ;
- **Use a DNS Challenge** activé, DNS Provider **Cloudflare**, et dans le champ
  « Credentials File Content » remplacer le jeton d'exemple par celui de l'étape 6.8 :
  `dns_cloudflare_api_token = LE_JETON` ;
- accepter les conditions de Let's Encrypt, **Save**.

Le défi DNS marche même avec le nuage orange et le mode Full (strict).

### Hôte du serveur Cocooning

**Hosts, Proxy Hosts, Add Proxy Host** :

- onglet **Details** : Domain Names `cocooning.exemple.fr`, Scheme `http`, Forward
  Hostname/IP `192.168.1.20` (l'adresse du conteneur), Forward Port `8080` ;
  **Block Common Exploits** et **Websockets Support** activés ;
- onglet **SSL** : le certificat créé plus haut, **Force SSL**, **HTTP/2 Support** et
  **HSTS Enabled** activés ;
- onglet **Advanced** : coller le contenu de `deploiement/npm/cocooning-avance.conf` :

```nginx
client_max_body_size 16m;
proxy_request_buffering off;
proxy_read_timeout 1h;
proxy_send_timeout 1h;
```

### Hôte de ntfy

Même chose avec Domain Names `ntfy.exemple.fr`, Forward Port `2586`, **Websockets Support**
activé, et dans **Advanced** le contenu de `deploiement/npm/ntfy-avance.conf` :

```nginx
proxy_buffering off;
proxy_request_buffering off;
proxy_read_timeout 3m;
proxy_send_timeout 3m;
client_max_body_size 1m;
```

## 8. Tester depuis l'extérieur

**Sur le PC** (ou mieux, sur un téléphone en 4G, Wi-Fi coupé) :

```powershell
curl.exe -s https://cocooning.exemple.fr/sante
```

Réponse attendue : `ok`. Puis :

```powershell
curl.exe -s https://ntfy.exemple.fr/v1/health
```

Réponse attendue : `{"healthy":true}`. Une erreur 502 vient de Nginx Proxy Manager (adresse ou
port faux, ou pare-feu du conteneur : vérifier `IP_NPM` dans `lxc.conf`). Une erreur 52x vient
de Cloudflare (certificat ou mode SSL).

## 9. Brancher l'appli

**Sur le PC**, dans `config\cocooning.properties` :

```properties
serveur.adresse=https://cocooning.exemple.fr
reveil.ntfy.adresse=https://ntfy.exemple.fr
```

Recompiler et installer l'appli. Le serveur du Proxmox est vide : il faut recréer l'espace
depuis un téléphone, puis inviter l'autre.

## 10. Sauvegardes

Deux protections, à mettre en place toutes les deux.

### A. Sauvegarde Proxmox du conteneur

Elle copie tout le conteneur, disque de données compris (médias inclus).

Interface web du Proxmox : **Datacenter, Backup, Add** :

- Node : le serveur ; Storage : un stockage de sauvegarde (idéalement un autre disque, un NAS
  ou un Proxmox Backup Server) ;
- Schedule : `03:00` ; Selection mode : **Include selected VMs**, cocher le conteneur `120` ;
- Mode : **Snapshot** ; Compression : **ZSTD** ;
- onglet **Retention** : par exemple Keep Daily `7`, Keep Weekly `4`.

**Create**, puis sélectionner la tâche et **Run now** pour un premier essai.

### B. Export chiffré quotidien

Une archive chiffrée chaque nuit (3 h 30) avec la base, les comptes ntfy et la configuration
(clé Firebase comprise). Le chiffrement utilise age : la clé privée n'est jamais sur le serveur.

**Sur le Proxmox**, entrer dans le conteneur :

```bash
pct enter 120
```

**Dans le conteneur** :

```bash
cocooning-creer-cle-sauvegarde
```

La clé privée (`AGE-SECRET-KEY-...`) s'affiche une seule fois : la copier dans un gestionnaire
de mots de passe avant de taper `oui`. Sans elle, aucune sauvegarde ne peut être relue. Puis un
premier essai :

```bash
systemctl start cocooning-sauvegarde && journalctl -u cocooning-sauvegarde -n 5 --no-pager
```

On doit lire `Sauvegarde écrite : /var/lib/cocooning/sauvegardes/cocooning-...tar.age`. Sortir
du conteneur avec `exit`. Les réglages (dossier, nombre de jours gardés, médias inclus ou non)
sont dans `/etc/cocooning/sauvegarde.conf`.

Les archives sont sur le disque des données, donc aussi dans la sauvegarde Proxmox. Pour en
garder une copie ailleurs, **sur le Proxmox** (adapter le nom du fichier) :

```bash
pct exec 120 -- ls /var/lib/cocooning/sauvegardes
```

```bash
pct pull 120 /var/lib/cocooning/sauvegardes/cocooning-2026-11-30-0330.tar.age /root/cocooning-2026-11-30-0330.tar.age
```

puis **sur le PC** :

```powershell
scp root@192.168.1.10:/root/cocooning-2026-11-30-0330.tar.age D:\Sauvegardes\
```

### Restaurer un export chiffré

**Sur le Proxmox**, copier l'archive dans le conteneur puis y entrer :

```bash
pct push 120 /root/cocooning-2026-11-30-0330.tar.age /root/cocooning-2026-11-30-0330.tar.age
```

```bash
pct enter 120
```

**Dans le conteneur** :

```bash
cocooning-restaurer /root/cocooning-2026-11-30-0330.tar.age
```

Le script demande la clé privée, montre ce qu'il a trouvé, demande confirmation, arrête le
serveur, garde l'ancienne base de côté, remet celle de la sauvegarde et redémarre.

## 11. Mettre à jour le serveur

Après une modification du serveur, refaire l'étape 2 (paquet et `scp` du `.tar`, pas besoin de
recopier la clé Firebase), puis **sur le Proxmox** :

```bash
cd /root && tar -xf cocooning-deploiement.tar && cd cocooning-deploiement && bash proxmox/deployer.sh
```

`lxc.conf`, la configuration et les données sont gardées. L'ancienne version du programme reste
dans `/opt/cocooning.precedent` du conteneur. Pour y revenir, **dans le conteneur** :

```bash
systemctl stop cocooning && mv /opt/cocooning /opt/cocooning.casse && mv /opt/cocooning.precedent /opt/cocooning && systemctl start cocooning
```

Un réglage du serveur se change **dans le conteneur** avec `nano /etc/cocooning/server.conf`
(chaque clé est commentée), puis `systemctl restart cocooning`.

## 12. Dépannage

| Symptôme | Où regarder |
|---|---|
| Le serveur ne démarre pas | `pct exec 120 -- journalctl -u cocooning -n 50 --no-pager` |
| `status=226/NAMESPACE` dans le journal | L'option nesting manque : `pct set 120 --features nesting=1` puis `pct reboot 120` |
| ntfy ne démarre pas | `pct exec 120 -- journalctl -u ntfy -n 50 --no-pager` |
| 502 Bad Gateway | Adresse et port dans Nginx Proxy Manager ; `pct exec 120 -- nft list ruleset` pour voir l'adresse autorisée |
| Plus de place pour les médias | `pct exec 120 -- df -h /var/lib/cocooning` ; agrandir : `pct resize 120 mp0 +20G` (et monter `medias.quota`) |
| La mémoire manque | `pct exec 120 -- free -m` ; le service est borné à 750 Mo, le tas Java à 384 Mo |
| Voir l'état des services | `pct exec 120 -- systemctl status cocooning ntfy cocooning-sauvegarde.timer --no-pager` |

## Ce qui n'est pas automatisé

- La règle de redirection des ports 80 et 443 de la box vers Nginx Proxy Manager.
- La configuration de Cloudflare et de Nginx Proxy Manager (étapes 6 et 7, dans leurs interfaces).
- Le DNS dynamique, si l'adresse publique de la box change.
- La copie des exports chiffrés hors du Proxmox (étape 10.B).
