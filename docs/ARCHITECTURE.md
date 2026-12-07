# Architecture

TrustVault is a modular monolith: one Spring Boot application with the React build inside it, MySQL for all state, and private object storage for file bytes (a local folder in development, a private S3 bucket on EC2). Every document operation goes through one authorisation method, and every successful action writes one hash-chained audit event in the same database transaction.

## Request lifecycle: opening a shared document

1. **Edge.** Locally: browser → Vite dev server (:5173), which proxies `/api` to the app (:8080), so the browser sees one origin. In the cloud: browser → Caddy (HTTPS) → the app container, which has no published port.
2. **Session.** Spring Session loads the session row from MySQL using the `TVSESSION` cookie. None → 401.
3. **CSRF.** GET is safe; POST and DELETE need `X-XSRF-TOKEN` matching the cookie. Missing → 403.
4. **Input.** `{id}` must parse as a UUID; anything else → the same 404 as an unknown document.
5. **Decision.** `DocumentAccessService.authorize(actorId, documentId, VIEW)` runs in a transaction. It locks the document row (`FOR SHARE`) and the caller's active share row (`FOR SHARE`). No access → 404, and the attempt goes to `security_events`.
6. **Object.** The stored object is opened by its `storage_key` from the database. Missing → rollback, 500, no event.
7. **Audit.** `AuditService.append(VIEW)` locks `audit_chain_head`, inserts the event, and the transaction commits.
8. **Stream.** Bytes are sent with `Cache-Control: no-store`; access is re-checked every 1 MiB, and a revoke aborts the transfer.

## Modules

| Package | Responsibility |
|---|---|
| `auth` | Register, sign in, sign out, session rotation, CSRF token endpoint, login rate limit; records LOGIN |
| `user` | Accounts, password policy, admin bootstrap |
| `document` | Upload (validate → store → row + UPLOAD), soft delete (row + DELETE → remove object), listings, metadata |
| `storage` | Local folder (development) or S3 (production); file-signature detection; filename sanitising; random keys |
| `sharing` | Share (owner only), revoke (owner or admin), list shares; records SHARE and REVOKE |
| `access` | `authorize()`, the only access decision; content preparation and streaming; HEAD refusal |
| `audit` | Append-only hash chain, HMAC seal, chain-head checkpoints, verifier, audit read endpoints |
| `monitoring` | `security_events` for refused attempts, plus `ACCESS_DENIED` log lines for CloudWatch |
| `common` | Error shape, request IDs, client IP behind proxies, SPA routing |
| `config` | Security filter chain, storage selection, properties, clock and password encoder |

## Data model

| Table | Key rules |
|---|---|
| `users` | Unique email (case-insensitive collation, stored lower-case); role USER or ADMIN; never hard-deleted |
| `documents` | Random UUID IDs (CHAR(36)); `storage_key` unique and server-generated; size 1 byte to 10 MB; soft delete via `deleted_at`; UNIQUE (id, owner_id) |
| `shares` | Composite FK (document_id, owner_id) → documents; recipient ≠ owner; at most one active share per document and recipient (UNIQUE on a generated `active_marker` column, MySQL's stand-in for a partial index); revoked rows kept |
| `audit_events` | `seq` gapless primary key; LOGIN has no document, every other action has one; metadata stored as text exactly as hashed; triggers block UPDATE and DELETE; TRUNCATE needs DROP, which the app never has |
| `audit_chain_head` | One row (last seq and hash), locked by every append |
| `security_events` | Refused attempts; insert-only; outside the chain |
| `SPRING_SESSION*` | Server-side sessions |

Two MySQL accounts: `tv_migrator` owns the schema (Flyway); `tv_app` runs the app, with INSERT and SELECT only on the audit tables. The full schema is in [DATABASE.md](DATABASE.md).

## Transaction boundaries

| Operation | One database transaction | Outside it |
|---|---|---|
| Login | Password check, LOGIN event | Session saved after the event commits |
| Upload | Document row + UPLOAD | Object stored first; deleted again if the transaction fails |
| Share / Revoke | Owner check, share row change, SHARE / REVOKE | — |
| View / Download | Locks, decision, object opened, VIEW / DOWNLOAD | Bytes streamed after commit |
| Delete | Lock FOR UPDATE, `deleted_at`, DELETE | Object removed after commit |

Locks are always taken document → share → chain head, so concurrent operations cannot deadlock.

## Audit chain

Each event's canonical form is a sequence of length-prefixed fields: version, seq, id, actor, action, document, time in epoch microseconds, metadata and previous hash. `event_hash` is SHA-256 of that form, and `event_mac` is HMAC-SHA256 of the hash with a key held outside the database. Every 60 seconds the chain head (seq, hash and its own HMAC) is written outside the database: to `data/audit-anchor/` locally, and to an S3 bucket with Object Lock on EC2. The verifier walks every event and reports the first GAP, BROKEN_LINK, MODIFIED, FORGED, HEAD_MISMATCH, CHECKPOINT_MISMATCH or CHECKPOINT_INVALID.
