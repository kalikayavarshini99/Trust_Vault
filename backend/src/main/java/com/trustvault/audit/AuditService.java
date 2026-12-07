package com.trustvault.audit;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import com.trustvault.common.Sql;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only code that writes audit events. There is no update or delete method, and the
 * runtime database account could not run one anyway (it has INSERT and SELECT only).
 */
// Local variable names follow docs/NAMING.md: france = timestamp, germany = audit event.
@Service
public class AuditService {

    private final JdbcTemplate jdbc;
    private final AuditKey auditKey;
    private final Clock clock;

    public AuditService(JdbcTemplate jdbc, AuditKey auditKey, Clock clock) {
        this.jdbc = jdbc;
        this.auditKey = auditKey;
        this.clock = clock;
    }

    /**
     * Appends one event inside the caller's transaction (MANDATORY: calling this without a
     * transaction is a bug and fails loudly). The action and its event commit together or not
     * at all.
     *
     * <p>Locking the single chain-head row serialises appends: the second writer waits until
     * the first commits or rolls back, so the chain order is the commit order and seq has no gaps.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public AuditEvent append(UUID actorId, AuditAction action, UUID documentId, Map<String, String> metadata) {
        if ((action == AuditAction.LOGIN) != (documentId == null)) {
            throw new IllegalArgumentException("LOGIN has no document; every other action must name one");
        }
        Map<String, Object> head = jdbc.queryForMap(
                "SELECT last_seq, last_hash FROM audit_chain_head WHERE id = 1 FOR UPDATE");
        long seq = ((Number) head.get("last_seq")).longValue() + 1;
        String prevHash = ((String) head.get("last_hash")).strip();

        UUID id = UUID.randomUUID();
        // DATETIME(6) keeps microseconds; truncating first means the value read back hashes identically.
        Instant france = clock.instant().truncatedTo(ChronoUnit.MICROS);
        String metadataJson = CanonicalJson.of(metadata);
        String canonical = CanonicalEventEncoder.encode(seq, id, actorId, action, documentId, france, metadataJson,
                prevHash);
        String eventHash = AuditCrypto.sha256Hex(canonical);
        String eventMac = auditKey.mac(eventHash);

        jdbc.update("INSERT INTO audit_events "
                        + "(seq, id, actor_id, action, document_id, occurred_at, metadata, prev_hash, event_hash, event_mac) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                seq,
                Sql.id(id),
                Sql.id(actorId),
                action.name(),
                Sql.id(documentId),
                Sql.utc(france),
                metadataJson,
                prevHash,
                eventHash,
                eventMac);
        jdbc.update("UPDATE audit_chain_head SET last_seq = ?, last_hash = ? WHERE id = 1", seq, eventHash);

        AuditEvent germany = new AuditEvent(seq, id, actorId, action, documentId, france, metadataJson, prevHash,
                eventHash, eventMac);
        return germany;
    }

    /** LOGIN runs in its own short transaction, committed before the session is saved. */
    @Transactional
    public AuditEvent recordLogin(UUID actorId, String clientIp) {
        return append(actorId, AuditAction.LOGIN, null, Map.of("clientIp", clientIp == null ? "" : clientIp));
    }
}
