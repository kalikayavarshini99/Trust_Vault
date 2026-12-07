# TrustVault

Secure document sharing where the wrong person cannot reach a file, revocation works on the very next request, and every action leaves one entry in a tamper-evident audit chain.

- **Backend:** Java 21, Spring Boot 4.1.3 (Spring Security 7, Spring Data JPA, Spring Session JDBC, Flyway), MySQL 8
- **Frontend:** React 19, TypeScript, Tailwind CSS 4, Axios, React Router
- **Your laptop:** runs without Docker. **Cloud options:** AWS EC2, or Vercel for the UI with Render for the API, external MySQL, and private S3 storage.

## Project structure

```
trustvault/
├── .env.local.example       copy to .env on your laptop        ← the only file you edit locally
├── .env.cloud.example       copy to .env on the EC2 instance   ← the only file you edit in the cloud
├── Dockerfile               builds the app image (React + Spring Boot in one JAR)
├── docker-compose.yml       the cloud setup: caddy + app + mysql
├── render.yaml              Render API service blueprint
├── vercel.json              Vercel root build and API proxy configuration
├── backend/                 Spring Boot application
│   └── src/main/resources/
│       ├── application.yml        how the app behaves everywhere (no secrets)
│       ├── application-prod.yml   only what changes in the cloud (S3, HTTPS cookies)
│       └── db/migration/          Flyway: V1 tables, V2 sessions, V3 triggers, V4 grants
├── frontend/                React app (Vite, Vercel rewrite config)
├── database/                one-time MySQL setup for your laptop, test-database reset
├── deploy/
│   ├── aws/                 IAM policy and S3 bucket policy to paste into the AWS console
│   ├── caddy/Caddyfile      HTTPS front door (automatic Let's Encrypt certificate)
│   ├── mysql-init/          creates the MySQL accounts on the container's first start
│   └── check-env.sh         checks the cloud .env before you start
├── docs/                    CONFIGURATION.md, DEPLOY-AWS.md, ARCHITECTURE.md, DATABASE.md
└── postman/                 API security collection
```

## How configuration works

There are three kinds of file, and you only ever edit one of them:

| File | What it holds | Do you edit it? |
|---|---|---|
| `application.yml` | How the app behaves everywhere. Every value that differs between machines is a `${NAME}` placeholder. | No |
| `application-prod.yml` | The few settings that change in the cloud: files go to S3, cookies are HTTPS-only, one proxy in front. | No |
| `.env` | Your values for the `${NAME}`s: passwords, the audit key, admin login, bucket names. | **Yes** |

Your laptop and the cloud use **the same variable names**; only the values differ. Spring Boot reads `.env` from the project folder on your laptop; in the cloud Docker Compose reads it and passes the values to the containers. `.env` is git-ignored. Every setting and the Flyway accounts are explained in [docs/CONFIGURATION.md](docs/CONFIGURATION.md).

## Prerequisites (your laptop)

Docker is **not** needed on your laptop.

| Tool | Version | Used for | Check it works |
|---|---|---|---|
| JDK | 21 (Eclipse Temurin or Amazon Corretto) | Backend | `java -version` shows 21 |
| Maven | 3.9 or later | Building and testing the backend | `mvn -v` |
| Node.js | 22 LTS or later (includes npm) | Frontend | `node -v` |
| MySQL Community Server | 8.4 LTS (8.0 also works) | The database for the app and the tests | `mysql --version` |
| Git | Any recent | Version control | `git --version` |

Optional: MySQL Workbench, Postman (API security collection in `postman/`), VS Code or IntelliJ IDEA.

### Installing MySQL

**Windows.** Download *MySQL Community Server 8.4 LTS* (the Windows MSI) from https://dev.mysql.com/downloads/mysql/ and run it. When the setup asks: keep port **3306**, keep the default (strong) password authentication, set a **root password** you will remember, and let MySQL run as a Windows service that starts automatically. Then add `C:\Program Files\MySQL\MySQL Server 8.4\bin` to your PATH, so that `mysql` works in a new terminal.

**macOS (Homebrew).** `brew install mysql@8.4` then `brew services start mysql@8.4`. Set a root password with `mysql_secure_installation`.

**Ubuntu / Debian.** `sudo apt install mysql-server`. Root logs in with `sudo mysql` (no password).

## Run it locally

### 1. Create the databases and accounts (once)

From the project folder, as MySQL root:

```bash
mysql -u root -p -e "source database/setup-local.sql"
```

(Ubuntu: `sudo mysql -e "source database/setup-local.sql"`. Or open the file in MySQL Workbench as root and run it.)

This creates the `trustvault` and `trustvault_test` databases and three accounts: `tv_migrator` (owns the tables), `tv_app` (what the app uses, with no right to edit or delete audit rows) and `tv_test_app` (the same, for the tests). They can only log in from your own computer.

### 2. Create your `.env` (once)

In the project folder:

```bash
copy .env.local.example .env     # Windows (Command Prompt or PowerShell)
cp .env.local.example .env       # macOS / Linux
```

The values already match step 1, so nothing needs changing. If you gave the MySQL accounts other passwords (for example `migrator123`), put those in `.env` instead: `DB_MIGRATOR_PASSWORD=migrator123`. Never write passwords into the `.yml` files.

### 3. Start the backend (http://localhost:8080)

```bash
cd backend
mvn spring-boot:run
```

The first start downloads the dependencies (a few minutes) and Flyway creates every table. Wait for `Started TrustVaultApplication`. The administrator from `.env` is created: `admin@trustvault.local` / `LocalAdminPass!2026`.

### 4. Start the frontend (http://localhost:5173), in a second terminal

```bash
cd frontend
npm install
npm run dev
```

Open http://localhost:5173. The dev server forwards `/api` to the backend, so the browser sees one site and cookies work as they will in production.

### 5. Try the whole flow

Use one normal window and one private (incognito) window, so you have two signed-in users.

1. Register **Asha** in the normal window and **Bala** in the private window.
2. As Asha: upload a PDF, then share it with Bala's email at **View**.
3. As Bala: open it under *Shared with me*. View works, and there is no Download button. The server refuses the download endpoint too: calling `/api/documents/<id>/download` directly (Postman, or the browser's address bar) returns 403.
4. As Asha: revoke Bala. As Bala: reload the same page or URL. It is now refused (404).
5. As Asha: open the document's audit trail. Sign in as admin (`admin@trustvault.local`), open the admin audit page and press **Verify the chain**.

Uploaded files go to `backend/data/documents/` and audit checkpoints to `backend/data/audit-anchor/`. Both are git-ignored.

### Run as one JAR, the way the cloud does

```bash
cd backend
mvn -Pfrontend package           # builds the React app and packs it into the JAR
java -jar target/trustvault.jar  # UI and API both on http://localhost:8080
```

## Run the tests

```bash
cd backend
mvn test     # unit tests only: hash chain, verifier, file checks, permission matrix. No database needed.
mvn verify   # unit + integration tests, against your local MySQL (database trustvault_test)
```

`mvn verify` needs MySQL running, step 1 done and your `.env` file (the tests read `DB_MIGRATOR_PASSWORD` from it). The tests refuse to run against any database whose name does not end in `_test`, so they can never touch your `trustvault` data.

The integration tests start the real application on a random port. They sign in through the real login endpoint, send real CSRF tokens, and connect as the least-privilege test account, exactly like production.

| Suite | Guarantee | What it tries |
|---|---|---|
| `G1UnauthorisedAccessIT` | G1 | Guessed and changed IDs, direct API calls, listings, malformed IDs, leaked fields |
| `G2RevocationIT`, `RevocationConcurrencyIT` | G2 | Old URLs after revoke, replayed sessions, 40 views racing a revoke, a download cut off mid-stream |
| `G3PermissionLevelIT` | G3 | VIEW calling download, self-upgrade, HEAD and Range tricks, cache headers |
| `G4OwnerOnlyIT` | G4 | Non-owners sharing, revoking and deleting; `ownerId` smuggled in the body; admin limits |
| `G5AuditTrailIT`, `AuditTamperDetectionIT` | G5 | Exactly one event per action, none for refusals, concurrent writers, then editing, deleting, reordering, forging and truncating events as the schema owner |
| `AuthFlowIT`, `UploadValidationIT` | Supporting | Session fixation, logout, CSRF, rate limiting, file-type spoofing, oversized and traversal filenames |

If a run is interrupted half-way, reset the test database with `mysql -u root -p -e "source database/reset-test-db.sql"`.

### API security collection

```bash
npx newman run postman/TrustVault-Security.postman_collection.json \
  -e postman/local.postman_environment.json --working-dir postman
```

## Moving to the cloud (EC2 + S3)

For Vercel frontend + Render backend deployment, see [docs/DEPLOY-RENDER-VERCEL.md](docs/DEPLOY-RENDER-VERCEL.md). This option still requires an external MySQL 8 service and private S3 buckets for persistent files and audit checkpoints; Render Free does not provide managed MySQL or persistent local files.

**No code changes.** The same code runs; three things are different, and all of them are already written:

| | Your laptop | The cloud |
|---|---|---|
| How it runs | `mvn spring-boot:run` + `npm run dev` | `docker compose up -d --build` (three containers) |
| Profile | default | `prod`, switched on by `docker-compose.yml` |
| `.env` | copied from `.env.local.example` | copied from `.env.cloud.example`, with real secrets |
| MySQL | installed on your laptop | the `mysql` container, data in a Docker volume |
| Documents | `backend/data/documents/` | private S3 bucket (`S3_BUCKET`) |
| Audit checkpoints | `backend/data/audit-anchor/` | S3 bucket with Object Lock (`ANCHOR_S3_BUCKET`) |
| HTTPS | none (http://localhost) | Caddy, free Let's Encrypt certificate for `DOMAIN` |
| Session cookie | sent over http | HTTPS only (`Secure`) |
| AWS access | none | the EC2 instance's IAM role; no access keys anywhere |

Before you deploy: `mvn verify` passes locally, and your code is pushed to your **private** GitHub repository.

The short version of the deployment (the full, click-by-click guide is [docs/DEPLOY-AWS.md](docs/DEPLOY-AWS.md)):

1. Create two private S3 buckets and an IAM role for EC2 (policies in `deploy/aws/`).
2. Launch an Ubuntu 24.04 t3.small with that role, ports 22 (your IP), 80 and 443, metadata hop limit 2, and attach an Elastic IP.
3. Point a domain at the Elastic IP (free: DuckDNS; or an A record at your registrar).
4. On the instance: install Docker, clone the repository, `cp .env.cloud.example .env`, fill it in, run `./deploy/check-env.sh`.
5. `docker compose up -d --build`. Open `https://<your domain>`.

## How it works

```
Browser (React) ──> Vite dev server :5173 ──/api──> Spring Boot :8080 (one JAR in production)
                    (cloud: Caddy, HTTPS)              ├─ Spring Security: session from MySQL, CSRF
                                                       ├─ Controllers: parse input only
                                                       ├─ Services ──> DocumentAccessService.authorize()   (every document operation)
                                                       │            └─> AuditService.append()               (same DB transaction)
                                                       ├─ MySQL: users, documents, shares, audit_events, sessions
                                                       ├─ Files: backend/data/documents (cloud: private S3, no public or presigned URLs)
                                                       └─ Audit checkpoints: backend/data/audit-anchor (cloud: S3 Object Lock)
```

1. **Authentication.** A server-side session stored in MySQL. The browser holds only an HttpOnly `TVSESSION` cookie, and the session ID changes at every sign-in.
2. **Authorisation.** `DocumentAccessService.authorize(actorId, documentId, operation)` decides every document operation from database rows. The client never supplies who it is, who owns what, or what it may do.
3. **Revocation.** Revoking sets `shares.revoked_at`. No permission is cached anywhere (not in the session, a token or a URL), so the next request is refused. A view being authorised at that moment holds a row lock, so it is recorded before the REVOKE or refused after it. A download already streaming re-checks access every 1 MiB and stops.
4. **Audit.** Each successful LOGIN, UPLOAD, SHARE, REVOKE, VIEW, DOWNLOAD and DELETE appends one event in the same transaction as the action. Events form a SHA-256 hash chain and carry an HMAC seal made with a key held outside the database. The chain head is copied outside the database every minute. The app's MySQL account can only INSERT and SELECT audit rows, and triggers block UPDATE and DELETE for everyone else.

More detail: [docs/CONFIGURATION.md](docs/CONFIGURATION.md), [docs/DEPLOY-AWS.md](docs/DEPLOY-AWS.md), [THREATS.md](THREATS.md) (threat model and the tests that prove each defence), [API_DOCUMENTATION.md](API_DOCUMENTATION.md), [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), [docs/DATABASE.md](docs/DATABASE.md), and the AI-assistance log in [PROMPTS.md](PROMPTS.md).

## Troubleshooting (your laptop)

| Symptom | Fix |
|---|---|
| `Could not resolve placeholder 'DB_APP_PASSWORD'` (or another name) | `.env` is missing or not in the project folder: step 2 |
| `Access denied for user 'tv_app'@'localhost'` (or `tv_migrator`) | Step 1 was not run, or `.env` has different passwords from MySQL |
| `mysql` is not recognised | Add MySQL's `bin` folder to PATH (see Installing MySQL) and open a new terminal |
| `ERROR 1419 ... binary logging is enabled` during startup | `log_bin_trust_function_creators` is off: rerun step 1 as root |
| `Port 8080 was already in use` | Stop the other program, or run `mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8081` and change the proxy target in `frontend/vite.config.ts` |
| Tests say they could not log in to MySQL | MySQL is not running, step 1 was not run, or `DB_MIGRATOR_PASSWORD` in `.env` is wrong |
| You changed a migration file and the app will not start (`Validate failed`) | Never edit a migration that already ran; undo the change and add a new `V5__....sql` instead |

Cloud problems are covered in [docs/DEPLOY-AWS.md](docs/DEPLOY-AWS.md#troubleshooting).

## Known limitations

- A user with view access receives the document's bytes in their browser. They can screenshot or save it. The server only guarantees that the download endpoint refuses them.
- Revocation stops future requests. It cannot recall copies already downloaded.
- A database administrator can still alter tables. TrustVault detects it (HMAC seal, external checkpoints) but cannot prevent it. Events written after the newest checkpoint, at most about a minute's worth, could be removed without detection by someone holding both the database and the HMAC key. Locally the checkpoints sit on the same disk; in the cloud they go to S3 Object Lock.
- Login rate-limit counters are in memory, which is correct for the single-instance deployment used here.
