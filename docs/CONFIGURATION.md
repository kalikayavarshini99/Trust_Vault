# Configuration explained

## The rule

You only ever edit **`.env`**. The YAML files describe how the app works and are the same on every machine; `.env` holds the values that are yours (passwords, keys, bucket names) and is never committed.

```
backend/src/main/resources/application.yml        how the app works, with ${NAME} placeholders
backend/src/main/resources/application-prod.yml   what is different in the cloud
.env                                              your values for the ${NAME}s
```

## How a value is found

Take `password: ${DB_APP_PASSWORD}` in `application.yml`. When the app starts, Spring Boot looks for `DB_APP_PASSWORD` in this order and uses the first one it finds:

1. a real environment variable called `DB_APP_PASSWORD` (this is how Docker passes values in the cloud);
2. the `.env` file in the project folder (this is how your laptop works; `application.yml` imports it with `spring.config.import`).

If neither has it, the app stops immediately with `Could not resolve placeholder 'DB_APP_PASSWORD'`. That is on purpose: a missing secret should stop the app, not be replaced by a guess. `${NAME:value}` means "use `value` if `NAME` is not set"; only harmless settings have such a default.

## Profiles: local and prod

- **Your laptop:** no profile is set, so only `application.yml` applies: files in `backend/data/`, plain-http cookies, no proxy.
- **The cloud:** `docker-compose.yml` sets `SPRING_PROFILES_ACTIVE=prod`, so `application-prod.yml` is read **on top of** `application.yml`. Only the keys it lists change: storage goes to S3, audit checkpoints go to S3 Object Lock, cookies become HTTPS-only, and the app trusts one proxy (Caddy) for the client's IP address.
- **Tests:** `@ActiveProfiles("test")` reads `backend/src/test/resources/application-test.yml`, and the test code points the app at the `trustvault_test` database.

## Every variable

| Variable | Your laptop (`.env.local.example`) | The cloud (`.env.cloud.example`) | Used by |
|---|---|---|---|
| `DB_MIGRATOR_PASSWORD` | `TvMigrator#Local2026` (from `setup-local.sql`) | `openssl rand -hex 24` | Flyway, at startup; the tests |
| `DB_APP_PASSWORD` | `TvApp#Local2026` | `openssl rand -hex 24` | the running app |
| `AUDIT_HMAC_KEY` | a fixed development key | `openssl rand -base64 32`, never changed afterwards | the audit seal |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | `admin@trustvault.local` / `LocalAdminPass!2026` | your own; password 12+ characters | creates the first administrator once |
| `MYSQL_ROOT_PASSWORD` | not used (your MySQL has its own root) | `openssl rand -hex 24` | the `mysql` container |
| `DOMAIN`, `ACME_EMAIL` | not used | your domain, your email | Caddy (HTTPS certificate) |
| `AWS_REGION`, `S3_BUCKET`, `ANCHOR_S3_BUCKET` | not used | your region and bucket names | S3 storage and checkpoints |

Set by `docker-compose.yml` itself, never in `.env`: `SPRING_PROFILES_ACTIVE=prod`, `DB_HOST=mysql` (the database container's name) and `DB_APP_HOST=%` (see below).

`.env` format, the same everywhere: `KEY=value`, one per line, no quotes, no spaces around `=`, comments on their own line starting with `#`. In the cloud, no `$` in values (Docker Compose would try to expand it).

## The two MySQL accounts and Flyway

```yaml
flyway:
  user: tv_migrator
  password: ${DB_MIGRATOR_PASSWORD}
  placeholders:
    app_role: "'tv_app'@'${DB_APP_HOST:localhost}'"
```

**What Flyway does.** At every startup, before the app serves anything, Flyway compares the files in `db/migration` with the `flyway_schema_history` table and runs the ones that have not run yet: `V1` creates the tables, `V2` the session tables, `V3` the triggers that make the audit log append-only, `V4` gives `tv_app` its permissions. Each file runs exactly once. Flyway also stores a checksum of each file, so if a file that already ran is edited later, the app refuses to start. To change the schema, add a new file (`V5__describe_change.sql`).

**Why two accounts.** Creating tables, triggers and permissions needs powerful rights, so Flyway logs in as `tv_migrator`, the owner of the tables, and only during startup. The running app logs in as `tv_app`, which can read and write rows but can never update or delete an audit event, drop a trigger or empty a table. Even a stolen app password cannot rewrite history.

**What `app_role` is.** `V4__grant_app_user.sql` contains lines such as:

```sql
GRANT SELECT, INSERT ON audit_events TO ${app_role};
```

Flyway replaces `${app_role}` with the value from `application.yml` before running the file, so MySQL receives `... TO 'tv_app'@'localhost';`. In MySQL an account is a name **plus the host it connects from**:

- on your laptop the app connects from the same computer, so the account is `'tv_app'@'localhost'`;
- in Docker the app connects from another container, so `docker-compose.yml` sets `DB_APP_HOST=%` and the account is `'tv_app'@'%'` (any host). MySQL is only on Docker's private network and its port is never opened, so "any host" means "any container on that network";
- the tests use their own account, `'tv_test_app'@'localhost'`.

The placeholder lets the same migration file work in all three places. The single quotes are MySQL's way of writing `'user'@'host'`; the outer double quotes are only there for YAML.

## Changing a password later

**Your laptop.** Change it in MySQL (`ALTER USER 'tv_app'@'localhost' IDENTIFIED BY 'new';` as root), then in `.env`.

**The cloud.** The `mysql` container creates the accounts only on its very first start, so changing `.env` alone is not enough:

```bash
docker compose exec mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD"'
mysql> ALTER USER 'tv_app'@'%' IDENTIFIED BY 'the-new-password';
```

Then put the same value in `.env` and run `docker compose up -d` so the app picks it up.

**Never change `AUDIT_HMAC_KEY`** once events exist: every earlier event would then verify as forged.
