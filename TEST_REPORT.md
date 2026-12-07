# Test report

This file records what has actually been run, where, and with what result. Update it each time you run the suites; never record a pass that did not happen.

## 2026-12-06 (evening): configuration, Docker and frontend changes, development workspace (Claude session)

Configuration moved to one `.env` file, the cloud deployment moved to Docker Compose (Caddy, app, MySQL), and the frontend was reworked. Maven Central and Docker Hub were not reachable here, so **the Spring Boot application was not started with the new YAML, and the Docker image was not built.** Run `mvn verify` locally, and the first `docker compose up -d --build` on EC2 is the first real build of the image.

| What | How | Result |
|---|---|---|
| Frontend | `npm run build` (TypeScript type-check + Vite) | Pass |
| Frontend screens | Production build against a mock API, screenshots with headless Chrome at 1360 px and 390 px: dashboard, document page with the revoke dialog open, upload, admin audit | Rendered as intended; no console errors |
| `docker-compose.yml` | `docker compose config` (Compose v5.7.1) with a filled-in sample `.env` | Valid; with `S3_BUCKET` removed it stops with "Set S3_BUCKET in .env" |
| `deploy/mysql-init/01-create-accounts.sh` | Run executed and sourced (as the MySQL image does) with a stand-in `mysql` client | Good passwords: the expected SQL; `CHANGE_ME` or a quote in a password: refused, exit 1 |
| Migrations with Docker-style accounts | V1–V4 applied as `tv_migrator`-style account at host `'%'` on MySQL 8.0.46, `${app_role}` = `'…'@'%'` | Pass; the app account gets the 8 table grants; `DELETE FROM audit_events` refused (1142) |
| Tests read `.env` | `TestDatabase` + `DotEnv` compiled with `javac`, run from a `backend/` folder with `.env` one level up | Reads `DB_MIGRATOR_PASSWORD` and logs in to `trustvault_test` |
| `deploy/check-env.sh` | Sample `.env` with a short admin password and mode 644 | Reports both problems and the unresolvable domain, exit 1 |

## 2026-12-06 (afternoon): MySQL port, development workspace (Claude session)

The project moved from PostgreSQL to MySQL and no longer uses Docker. The workspace could not reach Maven Central, so the Spring Boot application and its JUnit suites were **not compiled or run** here. The following were run, on MySQL 8.0.46 (binary logging on, case-sensitive table names, i.e. stricter than a default Windows install):

| What | How | Result |
|---|---|---|
| One-time setup | `database/setup-local.sql` as root, run twice | Pass; creates both databases and the three accounts; second run changes nothing |
| Flyway migrations V1–V4 | Applied with the `mysql` client as the non-root `tv_migrator`, to `trustvault` and `trustvault_test` | Pass; `tv_app` / `tv_test_app` end up with exactly the 8 table grants in V4 |
| Why `log_bin_trust_function_creators` | Same trigger creation with the setting off | Refused: `ERROR 1419 … binary logging is enabled`. Setting restored |
| Constraints and grants (21 attack statements as `tv_app`) | Duplicate email in other case, bad role, 11 MB document, share with wrong owner (composite FK), share to owner, bad permission, second active share, revoked_at without revoked_by, writing the generated column, LOGIN with a document, UPLOAD without one, unknown action; UPDATE / DELETE / TRUNCATE on audit_events; DELETE on security_events, users, documents; CREATE TABLE, DROP TRIGGER, ALTER, self-GRANT | All 21 refused by the intended constraint (errors 1062, 1452, 3819, 3105) or grant (error 1142) |
| Re-share after revoke | Revoke, then a new share for the same recipient | Allowed; 2 rows, 1 active (history kept) |
| Row locks the app needs | `FOR SHARE` on documents and shares, `FOR UPDATE` and UPDATE on `audit_chain_head`, `FOR UPDATE` on documents, as `tv_app` | Allowed |
| Append-only triggers | UPDATE and DELETE on `audit_events` and `security_events` as the schema owner | All refused, SQLSTATE 45000; rows still present |
| Audit SQL with the real classes | JDBC harness: the real `CanonicalEventEncoder`, `AuditCrypto`, `CanonicalJson`, `ChainVerification` and `common/Sql`, with the same statements as `AuditService.append` and `AuditRepository`, as `tv_test_app`, JVM time zone Asia/Kolkata, MariaDB Connector/J 2.7 (the only driver available here; the app uses MySQL Connector/J) | 12/12 pass: hash round trip; 8 × 25 concurrent appends, seq gapless; a revoke waited 706 ms behind an in-flight view and the VIEW landed before the REVOKE; app account refused with 1142 ×3; owner TRUNCATE detected as HEAD_MISMATCH |
| Hash chain and verifier, file checks | The earlier logic harness, recompiled against the current code | All pass |
| Java syntax | All 99 backend source files parsed with `javac`; then compiled without framework jars to list unresolved names | 0 syntax errors; every unresolved name is a Spring, Jakarta, Hibernate, AWS or JUnit class, none from the JDK or the project |
| Frontend | Clean `npm ci`, then `npm run build` (TypeScript type-check + Vite) | Pass; `npm ci` reports 0 vulnerabilities |

### Earlier, on PostgreSQL (superseded)

Before the switch, the same checks ran on PostgreSQL 16, and a full `mvn verify` on Windows ran 65 integration tests: 63 passed, and 2 (`AuditTamperDetectionIT.g5_05`, `g5_06`) failed on how they read the error message; they were fixed (see PROMPTS.md). Those results describe the PostgreSQL version and do not carry over: run the suite again on MySQL.

## Your first full run on MySQL

```bash
# Once, as MySQL root, from the project folder:
mysql -u root -p -e "source database/setup-local.sql"
# Then:
cd backend
mvn verify
```

Record here the date, Java, Maven and MySQL versions, and the number of tests run, failed and skipped. If anything fails, fix it, re-run, and add an entry to PROMPTS.md describing what the AI got wrong.

| Date | Command | Tests | Failures | Notes |
|---|---|---|---|---|
| | `mvn verify` (Windows, local MySQL, no Docker) | | | |

## Live system (EC2, Docker Compose)

| Date | Check | Result |
|---|---|---|
| | `docker compose up -d --build` completes; all three containers running | |
| | Postman collection against the HTTPS URL | |
| | Anonymous S3 object URL returns 403 | |
| | Revoke stops access immediately (manual) | |
| | Chain still valid after app restart | |
