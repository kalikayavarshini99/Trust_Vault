# Deploying TrustVault to AWS (EC2 + S3, with Docker)

```
Browser ──https──► EC2 instance (Elastic IP, ports 80/443 only)
                   ┌─────────────────────────────────────────────────────┐
                   │  caddy  ──►  app  ──►  mysql (volume: mysql-data)   │
                   │  HTTPS       :8080     :3306                        │
                   │  (public)    (private) (private, no internet)       │
                   └───────────────────┬─────────────────────────────────┘
                                       │ IAM instance role (no access keys)
                                       ▼
                       S3: documents bucket    S3: audit anchor bucket (Object Lock)
```

Time needed the first time: about two hours. Everything below is done once, except "Updating".

**Before you start:** `mvn verify` passes on your laptop, and the code is pushed to your **private** GitHub repository. Keep the repository private until the submission deadline.

## 1. Create the two S3 buckets

AWS console, region **Asia Pacific (Mumbai) ap-south-1** (or your own; use the same region everywhere). S3 → Create bucket:

| | Documents bucket | Audit anchor bucket |
|---|---|---|
| Name (globally unique) | `trustvault-docs-<yourname>` | `trustvault-anchor-<yourname>` |
| Block all public access | On | On |
| Default encryption | SSE-S3 | SSE-S3 |
| Object Lock | Off | **On** (Advanced settings, at creation; it cannot be added later) |

For the anchor bucket, then: Properties → Object Lock → Edit → Default retention **On**, mode **Governance**, **30 days**.

On **both** buckets: Permissions → Bucket policy → paste `deploy/aws/bucket-policy-https-only.json` with `BUCKET_NAME` replaced by that bucket's name. It refuses any request not made over HTTPS.

## 2. Create the instance role

IAM → Policies → Create policy → JSON → paste `deploy/aws/iam-policy.json` with `DOCS_BUCKET` and `ANCHOR_BUCKET` replaced. Name it `trustvault-s3`. It allows only: read, write and delete under `docs/` in the documents bucket; write and read under `checkpoints/` in the anchor bucket. No delete there, and nothing else in AWS.

IAM → Roles → Create role → AWS service → **EC2** → attach `trustvault-s3` → name it `trustvault-ec2-role`.

## 3. Launch the instance

EC2 → Launch instance:

| Setting | Value |
|---|---|
| Name | `trustvault` |
| AMI | Ubuntu Server 24.04 LTS (64-bit x86) |
| Instance type | `t3.small` (2 GB). Free Tier eligible for accounts created on or after 15 July 2025 |
| Key pair | Create new: `trustvault-key`, type RSA, format `.pem`. Keep the file safe |
| Security group | SSH 22 from **My IP**; HTTP 80 from Anywhere; HTTPS 443 from Anywhere. Nothing else |
| Storage | 20 GB gp3 |
| Advanced → IAM instance profile | `trustvault-ec2-role` |
| Advanced → Metadata version | **V2 only (token required)** |
| Advanced → Metadata response hop limit | **2** (the app runs inside a container, which counts as one extra hop; with 1 it cannot get the role's credentials) |

Never open 8080 or 3306: in this setup they are not even published on the instance.

Then EC2 → **Elastic IPs** → Allocate → Actions → Associate → your instance. Without it the public IP changes every time the instance stops.

On Windows, restrict the key file so SSH accepts it, then connect:

```powershell
icacls .\trustvault-key.pem /inheritance:r /grant:r "$($env:USERNAME):(R)"
ssh -i .\trustvault-key.pem ubuntu@<ELASTIC_IP>
```

## 4. Point a domain at the Elastic IP

HTTPS needs a domain name: Let's Encrypt does not issue certificates for a bare IP or for `ec2-….amazonaws.com` names, and the app's login cookie only travels over HTTPS.

- **Free (DuckDNS):** sign in at duckdns.org, add a sub-domain such as `trustvault-yourname`, put the Elastic IP in "current ip", press update. Your domain is `trustvault-yourname.duckdns.org`. DuckDNS has had outages; a paid domain is more reliable for the grading window.
- **Your own domain:** at the registrar, add an **A record**: host `@` (or `trustvault`), value = the Elastic IP.

Check from your laptop: `nslookup <your domain>` shows the Elastic IP.

## 5. Install Docker and get the code (on the instance)

```bash
sudo apt update && sudo apt -y upgrade
curl -fsSL https://get.docker.com | sudo sh        # Docker's official install script: Engine + Compose
sudo usermod -aG docker ubuntu && newgrp docker     # use docker without sudo
docker compose version                              # prints a version

# 2 GB of swap: building the image needs more memory than a t3.small has free
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

Get the code from your private repository with a read-only **deploy key**:

```bash
ssh-keygen -t ed25519 -f ~/.ssh/trustvault_deploy -N ""
cat ~/.ssh/trustvault_deploy.pub
```

GitHub → your repository → Settings → Deploy keys → Add deploy key → paste it, leave "Allow write access" **off**. Then:

```bash
GIT_SSH_COMMAND="ssh -i ~/.ssh/trustvault_deploy" git clone git@github.com:<you>/trustvault.git
cd trustvault
git config core.sshCommand "ssh -i ~/.ssh/trustvault_deploy"
```

(Alternative without GitHub: copy a zip of the project with `scp`. Delete your laptop's `.env` from the folder before zipping it.)

## 6. Create the cloud `.env`

```bash
cp .env.cloud.example .env
chmod 600 .env
openssl rand -hex 24      # run three times: MYSQL_ROOT_PASSWORD, DB_MIGRATOR_PASSWORD, DB_APP_PASSWORD
openssl rand -base64 32   # AUDIT_HMAC_KEY
nano .env                 # replace every CHANGE_ME; save with Ctrl+O, Enter, Ctrl+X
./deploy/check-env.sh     # must end with "All good"
```

Save `AUDIT_HMAC_KEY` in a password manager. If it is lost or changed, every existing audit event verifies as forged.

## 7. Start it

```bash
docker compose up -d --build
```

The first build takes several minutes (it downloads Node, Maven and the dependencies). Then:

```bash
docker compose ps                 # all three "running"; mysql "healthy"
docker compose logs -f app        # wait for "Started TrustVaultApplication", then Ctrl+C
docker compose logs caddy | grep -i "certificate obtained"
```

What happens on this first start: the `mysql` container creates the database and the `tv_migrator` and `tv_app` accounts; the app starts, Flyway (as `tv_migrator`) creates every table, trigger and grant, then the app runs as `tv_app` and creates the administrator; Caddy gets the Let's Encrypt certificate.

Open `https://<your domain>`.

## 8. Verify the live system

| Check | How | Expected | Proves |
|---|---|---|---|
| HTTPS | Open `https://<domain>`, then `http://<domain>` | Padlock; http redirects to https | Transport |
| Full flow | Two browsers (one private): register, upload, share at View, view, try download, revoke, reload | View works; download 403; after revoke 404 | G1, G2, G3 |
| Internal ports closed | PowerShell: `Test-NetConnection <ELASTIC_IP> -Port 8080`, then `-Port 3306` | `TcpTestSucceeded : False` both times | G1 |
| No direct S3 access | On the instance: `docker compose exec mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -e "SELECT storage_key FROM trustvault.documents LIMIT 1"'`; then from your laptop `curl -I https://<DOCS_BUCKET>.s3.ap-south-1.amazonaws.com/<that key>` | `403 Forbidden` | G1 |
| API attacks | Set `baseUrl` in `postman/prod.postman_environment.json` to `https://<domain>`, then `npx newman run postman/TrustVault-Security.postman_collection.json -e postman/prod.postman_environment.json --working-dir postman --env-var "adminEmail=<admin email>" --env-var "adminPassword=<admin password>"` | Every request passes | G1–G5 |
| Audit chain | Sign in as admin → Audit log → Verify the chain. After a minute: S3 → anchor bucket → `checkpoints/` | Intact; checkpoint files appear | G5 |
| Survives restart | `sudo reboot`, wait two minutes, sign in, verify the chain | Data still there; chain intact | Persistence |

Never save the admin password in `prod.postman_environment.json`: that file is committed. Record each result in `TEST_REPORT.md`, then put the live URL at the top of `README.md`.

## Updating

On your laptop: commit and push. On the instance:

```bash
cd ~/trustvault
git pull
docker compose up -d --build      # rebuilds the app; MySQL data and the certificate are kept
```

New Flyway migrations run on that start. Never edit a migration that has already run; add `V5__….sql` instead.

## Backups

```bash
docker compose exec mysql sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction trustvault' \
  | gzip > ~/trustvault-$(date +%F).sql.gz
```

Documents are in S3, so the database dump plus the two buckets is everything.

## Troubleshooting

| Symptom | Cause and fix |
|---|---|
| `docker compose up` says `required variable X is missing a value` | `X` is missing from `.env`: run `./deploy/check-env.sh` |
| `mysql` keeps restarting; its log says `TrustVault: DB_... must be a real password` | A password in `.env` is still `CHANGE_ME` or too short. Fix `.env`, then `docker compose down -v` (deletes the empty database) and `up` again |
| App log: `Access denied for user 'tv_app'` | `.env` passwords were changed after the first start. Set them back, or change them in MySQL (docs/CONFIGURATION.md, "Changing a password later") |
| App log: `Unable to load credentials` or S3 `Access Denied` | Hop limit is still 1 (EC2 → Actions → Instance settings → Modify instance metadata options → hop limit 2), the role is not attached, or a bucket name differs between `.env` and the IAM policy |
| App log: `Could not resolve placeholder` | A variable is missing from `.env` or from `docker-compose.yml` |
| Caddy log: `challenge failed` / `NXDOMAIN` | The domain does not point to the Elastic IP yet, or port 80 is not open to Anywhere. Fix it; Caddy retries by itself |
| `502` from the site | The app is still starting or has stopped: `docker compose logs app` |
| Sign-in works, then you are signed out at once | You used `http://`: the cookie is HTTPS-only |
| Build stops with `Killed` or the instance freezes | Not enough memory: add the swap from step 5 |
| SSH times out | Your own IP changed: edit the SSH rule back to My IP |

## Cost and clean-up

- `t3.small`: covered by the Free Tier credits for new accounts.
- The Elastic IP: $0.005 per hour (about $3.60 a month) for every public IPv4 address, attached or not.
- S3 and data transfer at this size: a few cents.
- DuckDNS and Let's Encrypt: free.

Set an AWS Budgets alert (for example $5) before you start. After grading: terminate the instance, **release the Elastic IP**, and empty and delete the buckets (objects in the anchor bucket can be deleted once their 30-day retention ends).
