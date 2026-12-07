# PROMPTS.md: how AI was used, and where it was wrong

AI tools were used throughout: ChatGPT/Gemini to draft the initial master prompt, and Claude to design and write the code. Every entry below happened. Commit links are filled in after the matching commit is pushed. Keep adding entries as you continue: especially every compile error or failing test from your first `mvn verify`, because those are real AI mistakes with real fixes.

Entry template:

```
## <date> — <short title>
**Task:** what I asked for
**Prompt (excerpt):** the actual words used
**What the AI proposed:** ...
**What was wrong or incomplete:** ...
**How it was found:** ...
**What changed:** ...
**Test:** the test that now covers it
**Commit:** <link>
**What I learned:** (in my own words)
```

---

## 2026-12-06: Master prompt pinned an unsupported framework version

**Task:** Define the technology stack for the project.

**Prompt (excerpt):** "Java 21 or a currently supported LTS Java version … Spring Boot 3.x or a compatible stable release."

**What the AI proposed:** The master prompt, drafted with another AI assistant before this project started, fixed the stack at Spring Boot 3.x.

**What was wrong or incomplete:** Spring Boot 3.5 received its last open-source release (3.5.16) in June 2026. A security-graded project would have started on a framework that no longer gets free security fixes.

**How it was found:** During design, Claude checked the current release status on spring.io instead of trusting the prompt. Spring's release post says to move to 4.0.x or 4.1.x.

**What changed:** The project uses Spring Boot 4.1.3, which brings Spring Security 7, Jackson 3, Hibernate 7 and Testcontainers 2. Starter names and APIs were checked against the 4.1.3 source (for example `spring-boot-starter-webmvc`, `spring-boot-starter-flyway`, and `DaoAuthenticationProvider(UserDetailsService)`).

**Test:** The whole suite runs on 4.1.3 (`mvn verify`).

**Commit:** _(add link)_

**What I learned:** _(write in your own words)_

---

## 2026-12-06: Audit tamper test did not test what its name claimed

**Task:** Write integration tests that tamper with the audit table as a database superuser and check that each kind of tampering is detected.

**Prompt (excerpt):** "…Attempt audit record modification … Change an event and verify chain failure…"

**What the AI proposed:** A test named "recomputed hash without the key is detected as forged". It overwrote one event's `event_hash` with an unrelated value, then accepted either MODIFIED or FORGED as the result.

**What was wrong or incomplete:** Overwriting the hash with junk is caught by the plain SHA-256 check (MODIFIED). The test therefore never exercised the HMAC seal, the layer that defends against an attacker who *correctly* recomputes the hash after editing. A loose `isIn("MODIFIED", "FORGED")` assertion hid this.

**How it was found:** Reviewing each tamper test against the scenario in THREATS.md (T25) before packaging.

**What changed:** The test now changes the metadata and recomputes a correct SHA-256 over the new canonical form, exactly as an attacker without the key would. It asserts precisely `FORGED` at that sequence number. The same scenario was run in a standalone harness against `ChainVerification` and returned `FORGED@3`.

**Test:** `AuditTamperDetectionIT.g5_10_recomputedHashWithoutTheKeyIsDetectedAsForged`, `ChainVerificationTest.rewriteWithoutTheKeyIsForged`

**Commit:** _(add link)_

**What I learned:** _(write in your own words)_

---

## 2026-12-06: A privilege-check SQL script used an invalid lock

**Task:** Check, against a real PostgreSQL 16, that the runtime role can take the row locks the access check needs but cannot modify audit rows.

**What the AI proposed:** A check script containing `SELECT count(*) FROM shares WHERE revoked_at IS NULL FOR SHARE`.

**What was wrong:** PostgreSQL rejects row locks combined with aggregates: `ERROR: FOR SHARE is not allowed with aggregate functions`. The script aborted that transaction, so the lock check never ran.

**How it was found:** Running the script on PostgreSQL 16 and reading the output instead of assuming it passed.

**What changed:** The check was rewritten to lock actual rows (`SELECT id … FOR SHARE`). It passed, as did `SELECT … FOR UPDATE` on `audit_chain_head` and the UPDATE of the head row. The same run confirmed that UPDATE, DELETE and TRUNCATE on `audit_events` are denied to the app role, and that the trigger stops even the table owner.

**Test:** `AuditTamperDetectionIT.g5_05_appRoleCannotUpdateDeleteOrTruncate`, `g5_06_triggerStopsEvenTheSchemaOwner`

**Commit:** _(add link)_

**What I learned:** _(write in your own words)_

---

## 2026-12-06: Landing-page chain drew a refused attempt as part of the audit chain

**Task:** Build the landing page's example audit trail.

**What the AI proposed:** The chain component drew the connecting line under every entry except the last.

**What was wrong:** In the example, the last entry is a refused attempt (old link after revoke). The line visually joined it to the chain. Refused attempts are deliberately not chain events (they go to `security_events`), so the picture contradicted the design.

**How it was found:** A screenshot of the built page.

**What changed:** The line is drawn only between two chained entries, and it stops before any refused entry.

**Test:** Visual check of the landing page.

**Commit:** _(add link)_

**What I learned:** _(write in your own words)_

---

## 2026-12-06: Append-only tests checked the wrong exception message

**Task:** Prove that the runtime database role cannot change the audit trail, and that the append-only trigger stops even a role that holds the privileges.

**Prompt (excerpt):** "…Attempt audit record modification…"

**What the AI proposed:** `AuditTamperDetectionIT.g5_05` and `g5_06` ran UPDATE, DELETE and TRUNCATE through Spring's `JdbcTemplate` and asserted that the thrown exception's message contained `permission denied` or `append-only`.

**What was wrong or incomplete:** Spring translates the PostgreSQL error into a `BadSqlGrammarException`. Since Spring Framework 6, that wrapper's message is only `PreparedStatementCallback; bad SQL grammar [<sql>]`. It no longer repeats the driver's message. The database refused every statement correctly, but the assertions looked at the wrapper, so both tests failed.

**How it was found:** My first full `mvn verify` (Windows, local PostgreSQL, no Docker). 65 integration tests ran, 63 passed and these 2 failed. The `Caused by:` lines in the output showed the expected PostgreSQL errors: `permission denied for table audit_events` and `table audit_events is append-only: UPDATE is not allowed`.

**What changed:** A helper `assertRefusedByDatabase` finds the `SQLException` inside the Spring exception and checks two things on it: the message, and the SQLSTATE `42501` (insufficient_privilege). The trigger raises that code on purpose. Both refusals were also run with `psql` against the migrations on PostgreSQL 16. All five returned `42501` with the expected text, and the row was still there afterwards.

**Test:** `AuditTamperDetectionIT.g5_05_appRoleCannotUpdateDeleteOrTruncate`, `AuditTamperDetectionIT.g5_06_triggerStopsEvenTheSchemaOwner`

**Commit:** _(add link)_

**What I learned:** _(write in your own words)_

---

## 2026-12-06: Switching to MySQL: the AI started a new schema instead of porting the working one

**Task:** Move the project from PostgreSQL to MySQL, run it without Docker Desktop, local first, EC2 and S3 later.

**Prompt (excerpt):** "i want to run this without docker desktop … First i want to develop locally then I move to cloud by using s3 and ec2 only … generate the entire code using mysql"

**What the AI proposed:** It began writing a fresh MySQL schema from the design document and overwrote `V1__core_schema.sql` and `V2__spring_session.sql`, before looking at the Java code that already ran on my machine. Its first `security_events` table used columns (`document_ref`, `detail`) that the Java code never writes, while the code inserts into `document_id`.

**What was wrong or incomplete:** The existing backend already compiled and passed 63 of 65 integration tests. A schema that does not match its SQL would have failed at the first refused request. Rewriting instead of porting also threw away verified work.

**How it was found:** Listing the workspace showed the existing project. The original PostgreSQL schema was recovered with `pg_dump` from the database the earlier checks had used, and compared with every SQL statement in the Java code.

**What changed:** The MySQL migrations now match the PostgreSQL schema column for column. Only the parts that differ were ported: UUIDs as `CHAR(36)` (`@JdbcTypeCode(SqlTypes.CHAR)`, plus a small `common/Sql.java` for hand-written SQL); `DATETIME(6)` in UTC, bound as `LocalDateTime` so the hashed time reads back exactly; the partial unique index became a UNIQUE key on a generated `active_marker` column; PostgreSQL's TRUNCATE trigger has no MySQL equivalent, so TRUNCATE is blocked by never granting DROP. Native `FOR SHARE` queries became JPQL with `@Lock`. Testcontainers was removed; tests use the local MySQL.

**Test:** On MySQL 8.0.46 with binary logging on: all four migrations as the non-root `tv_migrator`; 21 attack statements as `tv_app`, all refused by the intended constraint or grant; a JDBC harness running the real audit classes (12/12: hash round trip in India time, 200 concurrent appends gapless, revoke waits for an in-flight view, app account refused with error 1142, owner TRUNCATE detected as HEAD_MISMATCH). Still to do: full `mvn verify` on my machine.

**Commit:** _(add link)_

**What I learned:** _(write in your own words)_

---

## 2026-12-06: Configuration spread over three YAML files led to a password typed into YAML

**Prompt (excerpt):** "what is the role of flyway: user: tv_migrator password: migrator123 placeholders: app_role … i am bit confusion about yaml files give clear way"

**What the AI proposed:** Database passwords had defaults in `application-local.yml`, environment-variable placeholders in `application.yml`, and the same keys again without defaults in `application-prod.yml`. Changing a password meant knowing which of three files won.

**What was wrong or incomplete:** Nothing in it was wrong as such, but it was hard to follow: the YAML I was looking at had a literal password (`migrator123`) in it, and YAML files are exactly the kind of file that gets committed.

**How it was found:** My own confusion when I changed the MySQL password, then asking what each line meant.

**What changed:** One rule: only `.env` is edited. `application.yml` holds every setting with `${NAME}` placeholders and no secret defaults, and imports `.env` from the project folder; `application-local.yml` was removed; `application-prod.yml` lists only what differs in the cloud. Laptop and cloud use the same variable names (`.env.local.example`, `.env.cloud.example`), and the tests read `DB_MIGRATOR_PASSWORD` from the same `.env`. `docs/CONFIGURATION.md` explains every variable and the Flyway accounts.

**Test:** Not yet run with Spring Boot (Maven Central blocked in the AI's workspace). Run `mvn spring-boot:run` with and without `.env`: without it the app must stop with `Could not resolve placeholder`.

**Commit:** _(add link)_

**What I learned:** _(write in your own words)_

---

## 2026-12-06: Sign-out was unreachable on phones

**Prompt (excerpt):** "please enhance the frontend"

**What the AI proposed:** The original signed-in layout put the user's name and the Sign out button in a block marked `hidden md:block`.

**What was wrong or incomplete:** On screens narrower than 768 px that block never showed, so on a phone the only way to sign out was to open Profile. The navigation also scrolled sideways.

**How it was found:** Re-reading `Layout.tsx` while reworking the frontend.

**What changed:** Phones get a top bar with a menu button; the menu holds the navigation, the account details and Sign out. Also added: confirmation dialogs before revoke and delete, toasts, upload progress, list filtering, and a session-expired message when the server ends a session.

**Test:** Screenshot at 390 px wide against a mock API. Check it on a real phone after deployment.

**Commit:** _(add link)_

**What I learned:** _(write in your own words)_

---

## Design-stage corrections

These were caught while designing, before code, so they have no fix commit. They are worth explaining in the walkthrough.

- **`jsonb` would break hash verification.** PostgreSQL normalises `jsonb`: it reorders keys and drops whitespace. Metadata read back would no longer match the bytes that were hashed. Metadata is stored as `text`, exactly as hashed.
- **Nanosecond timestamps would break hash verification.** Java's `Instant.now()` carries nanoseconds and PostgreSQL stores microseconds. Timestamps are truncated to microseconds *before* hashing.
- **`SELECT … FOR UPDATE` needs UPDATE privilege.** Locking the last audit row would require granting UPDATE on `audit_events`, defeating append-only. A separate one-row `audit_chain_head` table is locked instead.
- **Spring MVC answers HEAD with the GET handler**, and browser PDF viewers use Range requests. Either would create VIEW events for requests that did not open the document. HEAD is refused (405) on content routes and Range is ignored.
- **Hard-deleting documents would force an UPDATE on audit rows** (`ON DELETE SET NULL`), which the trigger forbids. Documents are soft-deleted instead.
- **MySQL's `JSON` type has the same problem as `jsonb`:** it normalises key order. Audit metadata stays in a `TEXT` column after the switch to MySQL.
- **Creating triggers as a non-root account fails on MySQL with binary logging on** (`ERROR 1419`). Seen when testing the migrations; `database/setup-local.sql` sets `log_bin_trust_function_creators = 1` once, as root.
- **A container cannot reach the instance role with the default metadata hop limit of 1.** With IMDSv2, the token response must travel one extra hop into the Docker network. `docs/DEPLOY-AWS.md` sets the hop limit to 2 at launch.
