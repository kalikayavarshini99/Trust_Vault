# Database (MySQL 8.0 / 8.4)

Flyway creates everything from `backend/src/main/resources/db/migration/` the first time the app starts. You never run these by hand.

| Migration | What it does |
|---|---|
| `V1__core_schema.sql` | `users`, `documents`, `shares`, `audit_events`, `audit_chain_head`, `security_events`, with every constraint |
| `V2__spring_session.sql` | `SPRING_SESSION`, `SPRING_SESSION_ATTRIBUTES` (server-side sessions) |
| `V3__append_only_triggers.sql` | Triggers that reject UPDATE and DELETE on `audit_events` and `security_events` |
| `V4__grant_app_user.sql` | Table-level rights for the runtime account (`${app_role}`, e.g. `'tv_app'@'localhost'`) |

## Accounts

| Account | Used by | Rights |
|---|---|---|
| `root` | You, once, to run `database/setup-local.sql` | Everything |
| `tv_migrator` | Flyway at startup; the tamper tests | All rights on `trustvault` and `trustvault_test` only, WITH GRANT OPTION |
| `tv_app` | The running application | SELECT, INSERT, UPDATE on users, documents, shares; SELECT, UPDATE on audit_chain_head; **SELECT, INSERT only** on audit_events and security_events; full rights on the two session tables. No DELETE, DROP, ALTER or TRUNCATE anywhere |
| `tv_test_app` | The integration tests | The same as `tv_app`, on `trustvault_test` |

## Rules the database enforces

| Rule | How |
|---|---|
| One account per email, whatever the case | UNIQUE on `email` with the case-insensitive `utf8mb4_0900_ai_ci` collation |
| A share's owner is the document's owner | Composite foreign key `shares (document_id, owner_id)` → `documents (id, owner_id)` |
| Nobody shares with themselves | `CHECK (recipient_id <> owner_id)` |
| At most one active share per document and recipient | Generated column `active_marker` = 1 while active, NULL once revoked; UNIQUE (document_id, recipient_id, active_marker). MySQL has no partial indexes, and a UNIQUE key ignores NULLs, so revoked rows stay as history |
| A revoke records who revoked | `CHECK ((revoked_at IS NULL) = (revoked_by IS NULL))` |
| LOGIN has no document; every other event has one | `CHECK ((action = 'LOGIN') = (document_id IS NULL))` |
| Only the seven audit actions exist | `CHECK (action IN (...))` |
| Audit rows are never changed or removed | No UPDATE/DELETE grant for the app; triggers stop even the schema owner; TRUNCATE needs DROP, never granted |
| Files are at most 10 MB | `CHECK (size_bytes BETWEEN 1 AND 10485760)` |

## Types

- **IDs**: UUIDs stored as `CHAR(36)` text. Hibernate maps them with `@JdbcTypeCode(SqlTypes.CHAR)`; hand-written SQL uses `common/Sql.java`.
- **Times**: `DATETIME(6)` holding UTC. The JDBC URL sets `connectionTimeZone=UTC`, and the audit code binds `LocalDateTime` so the time read back is exactly the time that was hashed, whatever your computer's time zone.
- **Audit metadata**: `TEXT`, not MySQL's `JSON` type, because `JSON` reorders keys and the stored bytes must equal the hashed bytes.

## Why `log_bin_trust_function_creators`

With binary logging on (the MySQL 8 default), a non-root account may only create triggers when this server setting is 1. Without it, V3 fails with `ERROR 1419 ... You do not have the SUPER privilege and binary logging is enabled`. `setup-local.sql` sets it with `SET PERSIST`, so it survives restarts.

MySQL has marked this variable as deprecated since 8.0.34, so setting it prints a warning; it still works in 8.4 LTS. If a future MySQL version removes it, the alternative is to let Flyway run as an account with the SUPER-level right to create triggers (locally: root).
