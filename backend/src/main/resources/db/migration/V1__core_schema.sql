-- TrustVault core schema for MySQL 8.0 / 8.4.
-- IDs are UUID strings in CHAR(36). Every timestamp is DATETIME(6) holding UTC
-- (the JDBC URL pins the connection time zone to UTC).
-- Flyway runs this as the schema owner (tv_migrator); the app connects as tv_app (see V4).

CREATE TABLE users (
    id             CHAR(36)     NOT NULL,
    name           VARCHAR(100) NOT NULL,
    email          VARCHAR(254) NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    role           VARCHAR(16)  NOT NULL DEFAULT 'USER',
    status         VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at     DATETIME(6)  NOT NULL,
    CONSTRAINT pk_users PRIMARY KEY (id),
    -- The default utf8mb4_0900_ai_ci collation is case-insensitive, so this unique key is too.
    -- The app also stores emails lower-cased.
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_role   CHECK (role IN ('USER', 'ADMIN')),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE = InnoDB;

CREATE TABLE documents (
    id                 CHAR(36)     NOT NULL,
    owner_id           CHAR(36)     NOT NULL,
    original_filename  VARCHAR(255) NOT NULL,
    storage_key        VARCHAR(64)  NOT NULL,
    content_type       VARCHAR(100) NOT NULL,
    size_bytes         BIGINT       NOT NULL,
    checksum_sha256    CHAR(64)     NOT NULL,
    created_at         DATETIME(6)  NOT NULL,
    deleted_at         DATETIME(6)  NULL,
    CONSTRAINT pk_documents PRIMARY KEY (id),
    CONSTRAINT uq_documents_storage_key UNIQUE (storage_key),
    -- Lets shares reference (id, owner_id) together, so a share's owner is always the document's owner.
    CONSTRAINT uq_documents_id_owner UNIQUE (id, owner_id),
    CONSTRAINT fk_documents_owner FOREIGN KEY (owner_id) REFERENCES users (id),
    CONSTRAINT ck_documents_size CHECK (size_bytes BETWEEN 1 AND 10485760),
    INDEX ix_documents_owner (owner_id, deleted_at, created_at)
) ENGINE = InnoDB;

CREATE TABLE shares (
    id            CHAR(36)    NOT NULL,
    document_id   CHAR(36)    NOT NULL,
    owner_id      CHAR(36)    NOT NULL,
    recipient_id  CHAR(36)    NOT NULL,
    permission    VARCHAR(16) NOT NULL,
    created_at    DATETIME(6) NOT NULL,
    revoked_at    DATETIME(6) NULL,
    revoked_by    CHAR(36)    NULL,
    -- MySQL has no partial indexes. This column is 1 while the share is active and NULL once it
    -- is revoked. A UNIQUE key ignores NULLs, so (document, recipient, 1) can exist only once,
    -- while any number of revoked rows stay behind as history. The app never writes this column.
    active_marker TINYINT GENERATED ALWAYS AS (CASE WHEN revoked_at IS NULL THEN 1 ELSE NULL END) STORED,
    CONSTRAINT pk_shares PRIMARY KEY (id),
    CONSTRAINT fk_shares_document_owner FOREIGN KEY (document_id, owner_id) REFERENCES documents (id, owner_id),
    CONSTRAINT fk_shares_recipient  FOREIGN KEY (recipient_id) REFERENCES users (id),
    CONSTRAINT fk_shares_revoked_by FOREIGN KEY (revoked_by)   REFERENCES users (id),
    CONSTRAINT uq_shares_one_active UNIQUE (document_id, recipient_id, active_marker),
    CONSTRAINT ck_shares_not_to_owner CHECK (recipient_id <> owner_id),
    CONSTRAINT ck_shares_permission   CHECK (permission IN ('VIEW', 'DOWNLOAD')),
    CONSTRAINT ck_shares_revocation_pair CHECK ((revoked_at IS NULL) = (revoked_by IS NULL)),
    INDEX ix_shares_recipient_active (recipient_id, active_marker)
) ENGINE = InnoDB;

CREATE TABLE audit_events (
    seq          BIGINT      NOT NULL,   -- gapless; assigned under the chain-head lock, never AUTO_INCREMENT
    id           CHAR(36)    NOT NULL,
    actor_id     CHAR(36)    NOT NULL,
    action       VARCHAR(16) NOT NULL,
    document_id  CHAR(36)    NULL,
    occurred_at  DATETIME(6) NOT NULL,   -- UTC, microseconds: exactly the value that was hashed
    metadata     TEXT        NOT NULL,   -- canonical JSON stored byte-for-byte as hashed (not the JSON type, which reorders keys)
    prev_hash    CHAR(64)    NOT NULL,
    event_hash   CHAR(64)    NOT NULL,
    event_mac    CHAR(64)    NOT NULL,
    CONSTRAINT pk_audit_events PRIMARY KEY (seq),
    CONSTRAINT uq_audit_events_id   UNIQUE (id),
    CONSTRAINT uq_audit_events_hash UNIQUE (event_hash),
    CONSTRAINT fk_audit_events_actor    FOREIGN KEY (actor_id)    REFERENCES users (id),
    CONSTRAINT fk_audit_events_document FOREIGN KEY (document_id) REFERENCES documents (id),
    CONSTRAINT ck_audit_events_action CHECK (action IN ('LOGIN', 'UPLOAD', 'SHARE', 'REVOKE', 'VIEW', 'DOWNLOAD', 'DELETE')),
    -- LOGIN has no document; every other action names one.
    CONSTRAINT ck_audit_events_document CHECK ((action = 'LOGIN') = (document_id IS NULL)),
    INDEX ix_audit_events_document (document_id, seq),
    INDEX ix_audit_events_actor (actor_id, seq)
) ENGINE = InnoDB;

-- Exactly one row. Every audit append locks it FOR UPDATE, so appends are serialised and the
-- chain has one gapless order. It is a separate table because locking a row FOR UPDATE needs
-- UPDATE privilege, which the app account has here but never on audit_events.
CREATE TABLE audit_chain_head (
    id         TINYINT  NOT NULL,
    last_seq   BIGINT   NOT NULL,
    last_hash  CHAR(64) NOT NULL,
    CONSTRAINT pk_audit_chain_head PRIMARY KEY (id),
    CONSTRAINT ck_audit_chain_head_single CHECK (id = 1),
    CONSTRAINT ck_audit_chain_head_seq CHECK (last_seq >= 0)
) ENGINE = InnoDB;

INSERT INTO audit_chain_head (id, last_seq, last_hash) VALUES (1, 0, REPEAT('0', 64));

-- Denied attempts and failed logins. Kept OUT of the hash chain, so "exactly one audit event
-- per successful action" stays countable. No foreign keys: probes use random document IDs.
CREATE TABLE security_events (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    actor_id     CHAR(36)     NULL,
    action       VARCHAR(32)  NOT NULL,
    document_id  CHAR(36)     NULL,
    reason       VARCHAR(200) NOT NULL,
    client_ip    VARCHAR(64)  NULL,
    occurred_at  DATETIME(6)  NOT NULL,
    CONSTRAINT pk_security_events PRIMARY KEY (id),
    INDEX ix_security_events_time (occurred_at)
) ENGINE = InnoDB;
