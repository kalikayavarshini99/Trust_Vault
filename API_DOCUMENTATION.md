# TrustVault API

All endpoints are under `/api` and exchange JSON, except uploads (multipart) and content (file bytes). Authentication uses the `TVSESSION` session cookie. Every POST and DELETE must send the `X-XSRF-TOKEN` header equal to the `XSRF-TOKEN` cookie; `GET /api/auth/csrf` issues that cookie.

No endpoint accepts the caller's identity, a document's owner or the caller's permission level from the request. They are always read from the session and the database.

## Endpoints

| Method and path | Who may call | Success | Errors | Audit event |
|---|---|---|---|---|
| GET `/api/auth/csrf` | Anyone | 204, sets `XSRF-TOKEN` | — | — |
| POST `/api/auth/register` | Anyone | 201 `UserResponse` | 400 validation or unknown field, 409 email taken | — |
| POST `/api/auth/login` | Anyone (rate-limited) | 200 `UserResponse`, new `TVSESSION` | 401, 429 | LOGIN |
| POST `/api/auth/logout` | Session | 204 | 401 | — |
| GET `/api/auth/me` | Session | 200 `UserResponse` | 401 | — |
| POST `/api/documents` (multipart field `file`) | Session; owner is the caller | 201 `DocumentResponse` | 400 empty or missing, 413 over 10 MB, 415 type | UPLOAD |
| GET `/api/documents/owned` | Session | 200 `DocumentResponse[]` | 401 | — |
| GET `/api/documents/shared` | Session | 200 `SharedDocumentResponse[]` | 401 | — |
| GET `/api/documents/shared-by-me` | Session | 200 `SharedByMeResponse[]` | 401 | — |
| GET `/api/documents/{id}` | Owner or active recipient | 200 `DocumentDetailResponse` | 401, 404 | — |
| GET `/api/documents/{id}/view` | Owner, VIEW or DOWNLOAD recipient | 200 file, `inline` | 401, 404, 405 for HEAD | VIEW |
| GET `/api/documents/{id}/download` | Owner or DOWNLOAD recipient | 200 file, `attachment` | 401, 403 view-only, 404, 405 for HEAD | DOWNLOAD |
| DELETE `/api/documents/{id}` | Owner or admin | 204 | 401, 403 recipient, 404 | DELETE |
| POST `/api/documents/{id}/shares` | Owner | 201 `ShareResponse` | 400 self or bad body, 403 recipient or admin, 404 document or email, 409 already shared | SHARE |
| GET `/api/documents/{id}/shares` | Owner or admin | 200 `ShareResponse[]` (active and revoked) | 401, 403, 404 | — |
| DELETE `/api/documents/{id}/shares/{recipientId}` | Owner or admin | 204 | 401, 403, 404 no active share | REVOKE |
| GET `/api/documents/{id}/audit?page=0&size=50` | Owner or admin | 200 `AuditPage` | 401, 403, 404 | — |
| GET `/api/admin/audit?page=0&size=50` | Admin | 200 `AuditPage` | 401, 403 | — |
| GET `/api/admin/audit/verify` | Admin | 200 `VerificationResult` | 401, 403 | — |
| GET `/actuator/health` | Anyone | 200 `{"status":"UP"}` | — | — |

## Status codes

| Code | Meaning |
|---|---|
| 400 | Validation failed, malformed JSON, or an unknown field (for example a smuggled `ownerId`) |
| 401 | No valid session, or wrong credentials |
| 403 | The caller can see the document but not perform this operation; missing CSRF token; non-admin on an admin route |
| 404 | The document does not exist, was deleted, was never shared with the caller, or their access was revoked. All four look identical. |
| 405 | HEAD on a content route, or a method that does not exist (no route edits audit events) |
| 409 | Email already registered, or an active share already exists |
| 413 | File larger than 10 MB |
| 415 | File type not allowed (decided from the file's bytes) |
| 429 | Too many failed sign-ins |
| 500 | Unexpected error, with a request ID and never internals |

Error body:

```json
{ "status": 404, "error": "NOT_FOUND", "message": "Document not found", "requestId": "a1b2c3d4e5f6" }
```

## Examples

Share a document:

```http
POST /api/documents/7c1e5f0a-2d4b-4a8e-9f3c-1b2d3e4f5a6b/shares
Cookie: TVSESSION=…; XSRF-TOKEN=…
X-XSRF-TOKEN: …
Content-Type: application/json

{ "recipientEmail": "bala@example.com", "permission": "VIEW" }
```

```json
{
  "shareId": "0e9d8c7b-6a5f-4e3d-8c2b-1a0f9e8d7c6b",
  "documentId": "7c1e5f0a-2d4b-4a8e-9f3c-1b2d3e4f5a6b",
  "recipientId": "5b4a3c2d-1e0f-4a9b-8c7d-6e5f4a3b2c1d",
  "recipientName": "Bala",
  "recipientEmail": "bala@example.com",
  "permission": "VIEW",
  "createdAt": "2026-12-07T10:15:30.123456Z",
  "revokedAt": null,
  "status": "ACTIVE"
}
```

A view-only recipient calls download:

```json
403 { "status": 403, "error": "FORBIDDEN", "message": "Your access does not include download", "requestId": "…" }
```

An audit event (`AuditPage.items[]`):

```json
{
  "seq": 42,
  "id": "9a8b7c6d-5e4f-4a3b-2c1d-0e9f8a7b6c5d",
  "actorId": "5b4a3c2d-1e0f-4a9b-8c7d-6e5f4a3b2c1d",
  "actorEmail": "bala@example.com",
  "actorName": "Bala",
  "action": "VIEW",
  "documentId": "7c1e5f0a-2d4b-4a8e-9f3c-1b2d3e4f5a6b",
  "documentName": "Q3-board-pack.pdf",
  "occurredAt": "2026-12-07T10:16:02.481920Z",
  "metadata": { "fileName": "Q3-board-pack.pdf", "permission": "VIEW", "via": "SHARE" },
  "prevHash": "3f9a…",
  "eventHash": "b72c…"
}
```

Chain verification:

```json
{ "valid": false, "checkedCount": 56, "headSeq": 118, "checkpointsChecked": 2,
  "firstFailure": { "seq": 57, "reason": "MODIFIED", "detail": "The stored fields no longer match the event hash" } }
```

`reason` is one of GAP, BROKEN_LINK, MODIFIED, FORGED, HEAD_MISMATCH, CHECKPOINT_MISMATCH and CHECKPOINT_INVALID.

## Content responses

`/view` and `/download` stream the whole file with `Content-Length`, `Content-Type` (the type detected at upload), `Content-Disposition` (`inline` or `attachment` with an RFC 5987 filename), `Cache-Control: no-store` and `X-Content-Type-Options: nosniff`. Range requests are answered with the whole file (200), so one open is one audit event.
