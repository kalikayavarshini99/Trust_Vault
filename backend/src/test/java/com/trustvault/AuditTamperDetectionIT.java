package com.trustvault;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import com.trustvault.audit.AuditAction;
import com.trustvault.audit.AuditChainVerifier;
import com.trustvault.audit.AuditCrypto;
import com.trustvault.audit.CanonicalEventEncoder;
import com.trustvault.audit.CheckpointPublisher;
import com.trustvault.audit.VerificationResult;
import com.trustvault.support.IntegrationTestBase;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * G5 (tamper evidence). The application account cannot change the trail at all. The schema
 * owner can, but only after dropping the append-only triggers, and each kind of tampering is
 * then detected by the verifier. Every test restores the original rows and triggers afterwards.
 */
class AuditTamperDetectionIT extends IntegrationTestBase {

    /** The same statements as V3__append_only_triggers.sql, used to put the triggers back. */
    private static final String CREATE_UPDATE_TRIGGER = "CREATE TRIGGER trg_audit_events_block_update "
            + "BEFORE UPDATE ON audit_events FOR EACH ROW SIGNAL SQLSTATE '45000' "
            + "SET MESSAGE_TEXT = 'audit_events is append-only: UPDATE is not allowed'";
    private static final String CREATE_DELETE_TRIGGER = "CREATE TRIGGER trg_audit_events_block_delete "
            + "BEFORE DELETE ON audit_events FOR EACH ROW SIGNAL SQLSTATE '45000' "
            + "SET MESSAGE_TEXT = 'audit_events is append-only: DELETE is not allowed'";

    @Autowired
    private AuditChainVerifier verifier;

    @Autowired
    private CheckpointPublisher checkpoints;

    private JdbcTemplate superuser;
    private long target;

    @BeforeEach
    void createSomeHistory() {
        TestUser owner = signUp("tamper-owner");
        TestUser reader = signUp("tamper-reader");
        UUID documentId = uploadPdf(owner);
        share(owner, documentId, reader, "VIEW");
        reader.api().get("/api/documents/" + documentId + "/view");
        superuser = superuserJdbc();
        target = jdbc.queryForObject("SELECT max(seq) FROM audit_events", Long.class) - 1;
        assertThat(verifier.verify().valid()).isTrue();
    }

    @Test
    void g5_05_appRoleCannotUpdateDeleteOrTruncate() {
        // Refused by the table grants: the app account has INSERT and SELECT only.
        // MySQL error 1142, SQLSTATE 42000. TRUNCATE needs the DROP privilege, also never granted.
        assertRefusedByDatabase(() -> jdbc.update("UPDATE audit_events SET metadata = '{}' WHERE seq = ?", target),
                "command denied", "42000");
        assertRefusedByDatabase(() -> jdbc.update("DELETE FROM audit_events WHERE seq = ?", target),
                "command denied", "42000");
        assertRefusedByDatabase(() -> jdbc.execute("TRUNCATE TABLE audit_events"),
                "command denied", "42000");
    }

    @Test
    void g5_06_triggerStopsEvenTheSchemaOwner() {
        // Refused by the append-only triggers (SIGNAL SQLSTATE '45000'), which apply to accounts
        // that do hold UPDATE and DELETE.
        assertRefusedByDatabase(() -> superuser.update("UPDATE audit_events SET metadata = '{}' WHERE seq = ?", target),
                "append-only", "45000");
        assertRefusedByDatabase(() -> superuser.update("DELETE FROM audit_events WHERE seq = ?", target),
                "append-only", "45000");
    }

    /**
     * Spring wraps the MySQL error and its message no longer repeats the driver's message, so
     * the reason is checked on the SQLException inside it, together with its SQLSTATE.
     */
    private static void assertRefusedByDatabase(ThrowingCallable statement, String reason, String sqlState) {
        Throwable thrown = catchThrowable(statement);
        assertThat(thrown).isInstanceOf(DataAccessException.class);
        SQLException sqlError = firstSqlException(thrown);
        assertThat((Object) sqlError).as("SQLException inside %s", thrown).isNotNull();
        assertThat(sqlError.getMessage()).contains(reason);
        assertThat(sqlError.getSQLState()).isEqualTo(sqlState);
    }

    private static SQLException firstSqlException(Throwable thrown) {
        for (Throwable cause = thrown; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlError) {
                return sqlError;
            }
        }
        return null;
    }

    @Test
    void g5_07_modifiedEventIsDetected() {
        String original = superuser.queryForObject("SELECT metadata FROM audit_events WHERE seq = ?", String.class, target);
        withTriggersDropped(() -> superuser.update("UPDATE audit_events SET metadata = ? WHERE seq = ?",
                "{\"permission\":\"DOWNLOAD\"}", target));
        try {
            assertFailure(verifier.verify(), "MODIFIED", target);
        } finally {
            withTriggersDropped(() -> superuser.update("UPDATE audit_events SET metadata = ? WHERE seq = ?", original, target));
        }
        assertThat(verifier.verify().valid()).isTrue();
    }

    @Test
    void g5_08_deletedEventIsDetected() {
        Map<String, Object> row = superuser.queryForMap("SELECT * FROM audit_events WHERE seq = ?", target);
        withTriggersDropped(() -> superuser.update("DELETE FROM audit_events WHERE seq = ?", target));
        try {
            assertFailure(verifier.verify(), "GAP", target);
        } finally {
            reinsert(row);
        }
        assertThat(verifier.verify().valid()).isTrue();
    }

    @Test
    void g5_09_reorderedEventsAreDetected() {
        long next = target + 1;
        withTriggersDropped(() -> {
            superuser.update("UPDATE audit_events SET seq = -1 WHERE seq = ?", target);
            superuser.update("UPDATE audit_events SET seq = ? WHERE seq = ?", target, next);
            superuser.update("UPDATE audit_events SET seq = ? WHERE seq = -1", next);
        });
        try {
            assertFailure(verifier.verify(), "BROKEN_LINK", target);
        } finally {
            withTriggersDropped(() -> {
                superuser.update("UPDATE audit_events SET seq = -1 WHERE seq = ?", next);
                superuser.update("UPDATE audit_events SET seq = ? WHERE seq = ?", next, target);
                superuser.update("UPDATE audit_events SET seq = ? WHERE seq = -1", target);
            });
        }
        assertThat(verifier.verify().valid()).isTrue();
    }

    @Test
    void g5_10_recomputedHashWithoutTheKeyIsDetectedAsForged() {
        Map<String, Object> row = superuser.queryForMap("SELECT * FROM audit_events WHERE seq = ?", target);
        // The attacker edits the event AND recomputes its SHA-256 correctly, so the hash matches
        // the new content. Without the server's HMAC key, the seal no longer matches.
        String forgedMetadata = "{\"permission\":\"DOWNLOAD\"}";
        String forgedHash = AuditCrypto.sha256Hex(CanonicalEventEncoder.encode(
                ((Number) row.get("seq")).longValue(),
                uuidOf(row.get("id")),
                uuidOf(row.get("actor_id")),
                AuditAction.valueOf((String) row.get("action")),
                uuidOf(row.get("document_id")),
                utcInstant(row.get("occurred_at")),
                forgedMetadata,
                ((String) row.get("prev_hash")).strip()));
        withTriggersDropped(() -> superuser.update(
                "UPDATE audit_events SET metadata = ?, event_hash = ? WHERE seq = ?", forgedMetadata, forgedHash, target));
        try {
            assertFailure(verifier.verify(), "FORGED", target);
        } finally {
            withTriggersDropped(() -> superuser.update("UPDATE audit_events SET metadata = ?, event_hash = ? WHERE seq = ?",
                    row.get("metadata"), ((String) row.get("event_hash")).strip(), target));
        }
        assertThat(verifier.verify().valid()).isTrue();
    }

    @Test
    void g5_11_truncatedTailIsCaughtByTheExternalCheckpoint() throws Exception {
        assertThat(checkpoints.publishNow()).isPresent();
        long last = jdbc.queryForObject("SELECT max(seq) FROM audit_events", Long.class);
        Map<String, Object> row = superuser.queryForMap("SELECT * FROM audit_events WHERE seq = ?", last);
        String previousHash = ((String) row.get("prev_hash")).strip();
        String lastHash = ((String) row.get("event_hash")).strip();
        // A careful attacker removes the newest event AND rewinds the head row so the chain looks complete.
        withTriggersDropped(() -> {
            superuser.update("DELETE FROM audit_events WHERE seq = ?", last);
            superuser.update("UPDATE audit_chain_head SET last_seq = ?, last_hash = ? WHERE id = 1", last - 1, previousHash);
        });
        try {
            assertFailure(verifier.verify(), "CHECKPOINT_MISMATCH", last);
        } finally {
            reinsert(row);
            superuser.update("UPDATE audit_chain_head SET last_seq = ?, last_hash = ? WHERE id = 1", last, lastHash);
        }
        assertThat(verifier.verify().valid()).isTrue();
    }

    private void assertFailure(VerificationResult result, String reason, long seq) {
        assertThat(result.valid()).isFalse();
        assertThat(result.firstFailure().reason()).isEqualTo(reason);
        assertThat(result.firstFailure().seq()).isEqualTo(seq);
    }

    /**
     * MySQL cannot disable a trigger, so the tampering "attacker" drops both and the test puts
     * them back afterwards. Each DDL statement commits on its own in MySQL.
     */
    private void withTriggersDropped(Runnable tampering) {
        superuser.execute("DROP TRIGGER IF EXISTS trg_audit_events_block_update");
        superuser.execute("DROP TRIGGER IF EXISTS trg_audit_events_block_delete");
        try {
            tampering.run();
        } finally {
            superuser.execute(CREATE_UPDATE_TRIGGER);
            superuser.execute(CREATE_DELETE_TRIGGER);
        }
    }

    /** Puts a deleted row back exactly as it was (the values come straight from queryForMap). */
    private void reinsert(Map<String, Object> row) {
        superuser.update("INSERT INTO audit_events (seq, id, actor_id, action, document_id, occurred_at, metadata, "
                        + "prev_hash, event_hash, event_mac) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                row.get("seq"),
                row.get("id"),
                row.get("actor_id"),
                row.get("action"),
                row.get("document_id"),
                utcLocal(row.get("occurred_at")),
                row.get("metadata"),
                ((String) row.get("prev_hash")).strip(),
                ((String) row.get("event_hash")).strip(),
                ((String) row.get("event_mac")).strip());
    }

    private static UUID uuidOf(Object value) {
        return value == null ? null : UUID.fromString(value.toString().strip());
    }

    /** DATETIME(6) comes back as LocalDateTime (UTC wall-clock) from Connector/J; older drivers give Timestamp. */
    private static LocalDateTime utcLocal(Object value) {
        if (value instanceof LocalDateTime local) {
            return local;
        }
        return LocalDateTime.ofInstant(((Timestamp) value).toInstant(), ZoneOffset.UTC);
    }

    private static Instant utcInstant(Object value) {
        return utcLocal(value).toInstant(ZoneOffset.UTC);
    }
}
