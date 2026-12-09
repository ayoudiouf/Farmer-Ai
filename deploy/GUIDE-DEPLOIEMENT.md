# Déployer FarmerAI sur le VPS Contabo (mise à jour automatique depuis GitHub)

Une fois ce guide suivi **une seule fois**, il suffit de faire :

```bash
git add . && git commit -m "ma modification" && git push
```

sur la branche `main` : GitHub Actions se connecte au serveur, récupère le code, reconstruit les conteneurs et redémarre le site (3 à 10 minutes selon ce qui a changé). Le suivi se fait dans l'onglet **Actions** du dépôt.

## Ce qui tourne sur le serveur

| Conteneur | Rôle |
|---|---|
| `caddy` | Sert le site Angular, gère le **HTTPS automatique** (Let's Encrypt) et transmet `api.<domaine>` au backend |
| `backend` | API Spring Boot (port 8080, non exposé sur Internet) |
| `cnn-service` | Détection de maladies (FastAPI + PyTorch CPU) |
| `db` | PostgreSQL 16 (données dans un volume Docker persistant) |

Fichiers : `docker-compose.prod.yml`, `deploy/Caddyfile`, `deploy/deploy.sh`, `deploy/backup-db.sh`, `.github/workflows/deploy.yml`.

---

## Étape 1 : commander le VPS

Contabo Cloud VPS 4 (4 vCPU, 8 Go RAM) avec l'image **Ubuntu 24.04**. Notez l'**adresse IP** et le mot de passe root reçus par e-mail.

## Étape 2 : pointer le domaine vers le VPS

Chez le fournisseur du domaine (ou Cloudflare), créez/modifiez ces enregistrements **A** vers l'IP du VPS :

| Nom | Type | Valeur |
|---|---|---|
| `@` (farmerai.tech) | A | IP du VPS |
| `www` | A | IP du VPS |
| `api` | A | IP du VPS |

Si le domaine pointe aujourd'hui vers Vercel, ces enregistrements remplacent ceux de Vercel. Avec Cloudflare, laissez le nuage **gris** (DNS only) le temps que Caddy obtienne les certificats.

## Étape 3 : préparer le serveur (une seule fois)

Connectez-vous en root depuis votre ordinateur :

```bash
ssh root@IP_DU_VPS
```

Puis copiez-collez :

```bash
# Mises à jour + pare-feu
apt update && apt upgrade -y
apt install -y git ufw
ufw allow OpenSSH && ufw allow 80 && ufw allow 443 && ufw --force enable

# Docker
curl -fsSL https://get.docker.com | sh

# Utilisateur dédié au déploiement
adduser --disabled-password --gecos "" deploy
usermod -aG docker deploy
mkdir -p /opt/farmerai && chown deploy:deploy /opt/farmerai

# Mémoire d'appoint (utile pendant les builds)
fallocate -l 4G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
echo '/swapfile none swap sw 0 0' >> /etc/fstab
```

## Étape 4 : récupérer le code et créer le fichier `.env`

```bash
su - deploy
git clone https://github.com/ayoudiouf/Farmer-Ai.git /opt/farmerai
cd /opt/farmerai
cp deploy/.env.example .env
nano .env
```

Remplissez au minimum `FRONTEND_DOMAIN`, `API_DOMAIN`, `ACME_EMAIL`, `CORS_ALLOWED_ORIGINS`, `DB_PASSWORD`, `JWT_SECRET`, puis les clés des services que vous utilisez (Anthropic, PayDunya, WhatsApp…). Pour générer des valeurs sûres :

```bash
openssl rand -hex 24      # pour DB_PASSWORD
openssl rand -base64 48   # pour JWT_SECRET
```

Ce fichier reste **uniquement sur le serveur** : il n'est jamais envoyé sur GitHub.

> Si le domaine change, pensez aussi à `frontend/src/environments/environment.prod.ts` (`apiUrl`).

## Étape 5 : premier démarrage

Toujours en tant que `deploy` :

```bash
bash /opt/farmerai/deploy/deploy.sh
```

Le premier build prend 10 à 15 minutes (téléchargement de PyTorch, Maven, npm). Ensuite, ouvrez `https://farmerai.tech` : le cadenas HTTPS doit apparaître.

## Étape 6 : brancher GitHub (déploiement automatique)

**6.1 Créer une clé SSH réservée au déploiement**, sur le serveur, en tant que `deploy` :

```bash
ssh-keygen -t ed25519 -f ~/.ssh/github_deploy -N "" -C "github-actions"
cat ~/.ssh/github_deploy.pub >> ~/.ssh/authorized_keys
chmod 600 ~/.ssh/authorized_keys
cat ~/.ssh/github_deploy        # clé PRIVÉE : à copier dans GitHub
ssh-keyscan localhost           # pour VPS_KNOWN_HOSTS (remplacer "localhost" par l'IP)
```

**6.2 Ajouter les secrets** dans GitHub : dépôt **Farmer-Ai > Settings > Secrets and variables > Actions > New repository secret**.

| Nom du secret | Valeur |
|---|---|
| `VPS_HOST` | IP du VPS |
| `VPS_USER` | `deploy` |
| `VPS_SSH_KEY` | tout le contenu de `~/.ssh/github_deploy` (de `-----BEGIN` à `-----END…-----` inclus) |
| `VPS_PORT` | facultatif, seulement si SSH n'est pas sur le port 22 |
| `VPS_KNOWN_HOSTS` | facultatif mais conseillé : la sortie de `ssh-keyscan IP_DU_VPS` |

Ne partagez jamais la clé privée ailleurs que dans ce secret.

**6.3 Tester** : onglet **Actions > Deploy VPS > Run workflow**, ou faites un petit commit sur `main`. La coche verte signifie que le site est à jour.

## Étape 7 : sauvegardes de la base

```bash
crontab -e
# ajouter la ligne :
0 3 * * * bash /opt/farmerai/deploy/backup-db.sh >> /home/deploy/backup.log 2>&1
```

Les sauvegardes vont dans `/home/deploy/backups` (14 jours conservés). Pensez à en copier régulièrement une hors du serveur.

---

## Commandes utiles (en tant que `deploy`, dans `/opt/farmerai`)

```bash
docker compose -f docker-compose.prod.yml ps                 # état des conteneurs
docker compose -f docker-compose.prod.yml logs -f backend    # logs du backend
docker compose -f docker-compose.prod.yml restart backend    # redémarrer un service
bash deploy/deploy.sh                                        # redéployer à la main
```

**Modèle CNN** : pour installer un `checkpoint.pt` entraîné :

```bash
docker compose -f docker-compose.prod.yml cp checkpoint.pt cnn-service:/app/models/checkpoint.pt
docker compose -f docker-compose.prod.yml restart cnn-service
```

**Revenir à une version précédente** : sur GitHub, faites un `git revert` du commit fautif et poussez sur `main` ; le déploiement repart automatiquement.

## En cas de problème

- **Le workflow échoue à "Déployer"** : ouvrez le job dans l'onglet Actions, les derniers logs du backend y sont affichés.
- **Pas de HTTPS** : vérifiez que les enregistrements DNS pointent bien vers l'IP (`ping farmerai.tech`) et regardez `docker compose -f docker-compose.prod.yml logs caddy`.
- **Erreur CORS dans le navigateur** : vérifiez `CORS_ALLOWED_ORIGINS` dans `.env`, puis `bash deploy/deploy.sh`.
