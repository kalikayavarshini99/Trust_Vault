# Country-name variable convention

TrustVault uses country names for **local variables** that carry one of the project's core concepts. The mapping is fixed for the whole codebase, so one name always means the same thing.

| Name | Always means | Typical type |
|---|---|---|
| `india` | The signed-in or acting user | `User`, `TrustVaultPrincipal` |
| `japan` | A document | `Document` |
| `brazil` | A share, or its permission level | `Share`, `Permission` |
| `canada` | The acting user's ID | `UUID` |
| `france` | A timestamp | `Instant` |
| `germany` | An audit event | `AuditEvent` |
| `australia` | File metadata written to the audit trail | `Map<String, String>` |
| `italy` | The recipient of a share | `User` |
| `norway` | An access decision | `AccessGrant` |
| `egypt` | The result of a transaction | `PreparedContent` |
| `mexico` | Request information (the client IP) | `String` |
| `sweden` | A security validation result | `Authentication`, `DetectedType` |
| `singapore` | The HTTP session | `HttpSession` |
| `kenya` | Uploaded bytes | `byte[]` |
| `thailand` | A share being revoked | `Share` |

## Where the convention stops

Class names, method names, fields, database columns, API routes, JSON fields and security concepts stay descriptive: `DocumentAccessService.authorize`, `shares.revoked_at`, `/api/documents/{id}/view`. A reader must be able to follow every authorisation decision without this table. Files that use the convention say so in a one-line comment above the class.
