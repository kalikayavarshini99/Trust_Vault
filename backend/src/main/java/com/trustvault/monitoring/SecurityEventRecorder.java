package com.trustvault.monitoring;

import java.time.Clock;
import java.util.UUID;

import com.trustvault.common.Sql;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Records refused attempts (denied document access, failed or rate-limited logins).
 *
 * <p>These go to {@code security_events}, outside the hash chain, in their own transaction:
 * the request that triggered them is being rolled back, and its refusal must still be kept.
 * Each one is also logged with a fixed keyword (ACCESS_DENIED) so it is easy to search the
 * logs, locally or on EC2.
 */
@Component
public class SecurityEventRecorder {

    private static final Logger log = LoggerFactory.getLogger("SECURITY");

    private final JdbcTemplate jdbc;
    private final TransactionTemplate ownTransaction;
    private final Clock clock;

    public SecurityEventRecorder(JdbcTemplate jdbc, PlatformTransactionManager transactionManager, Clock clock) {
        this.jdbc = jdbc;
        this.ownTransaction = new TransactionTemplate(transactionManager);
        this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    public void record(UUID actorId, String action, UUID documentId, String reason, String clientIp) {
        String safeReason = truncate(reason, 200);
        log.warn("ACCESS_DENIED action={} actor={} document={} reason={} ip={}",
                action, actorId, documentId, safeReason, clientIp);
        try {
            ownTransaction.executeWithoutResult(status -> jdbc.update(
                    "INSERT INTO security_events (actor_id, action, document_id, reason, client_ip, occurred_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?)",
                    Sql.id(actorId),
                    truncate(action, 32),
                    Sql.id(documentId),
                    safeReason,
                    truncate(clientIp, 64),
                    Sql.utc(clock.instant())));
        } catch (RuntimeException e) {
            // Never let monitoring hide the original refusal from the client.
            log.error("Could not persist security event {}", action, e);
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
