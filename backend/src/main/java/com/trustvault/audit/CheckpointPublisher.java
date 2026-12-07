package com.trustvault.audit;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;

import com.trustvault.config.TrustVaultProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every minute, copies the current chain head (seq + hash, sealed with the HMAC key) to the
 * anchor store. A later rewrite of history before that point no longer matches the copy.
 * Events newer than the latest checkpoint are covered only by the hash chain and HMAC.
 */
@Component
public class CheckpointPublisher {

    private static final Logger log = LoggerFactory.getLogger(CheckpointPublisher.class);

    private final AuditRepository auditRepository;
    private final AnchorStore anchorStore;
    private final AuditKey auditKey;
    private final Clock clock;
    private final boolean enabled;
    private long lastPublishedSeq = -1;

    public CheckpointPublisher(AuditRepository auditRepository, AnchorStore anchorStore, AuditKey auditKey,
            Clock clock, TrustVaultProperties properties) {
        this.auditRepository = auditRepository;
        this.anchorStore = anchorStore;
        this.auditKey = auditKey;
        this.clock = clock;
        this.enabled = properties.audit().checkpointsEnabled();
    }

    @Scheduled(fixedDelayString = "${trustvault.audit.checkpoint-interval-ms:60000}",
            initialDelayString = "${trustvault.audit.checkpoint-interval-ms:60000}")
    public void publishOnSchedule() {
        if (!enabled) {
            return;
        }
        try {
            publishNow();
        } catch (RuntimeException | IOException e) {
            log.error("Audit checkpoint could not be written", e);
        }
    }

    public synchronized Optional<Checkpoint> publishNow() throws IOException {
        Map<String, Object> head = auditRepository.head();
        long seq = ((Number) head.get("last_seq")).longValue();
        String hash = ((String) head.get("last_hash")).strip();
        if (seq == 0 || seq == lastPublishedSeq) {
            return Optional.empty();
        }
        Checkpoint checkpoint = new Checkpoint(seq, hash, clock.instant(), auditKey.mac(Checkpoint.macInput(seq, hash)));
        anchorStore.write(checkpoint);
        lastPublishedSeq = seq;
        log.info("Audit checkpoint written at seq {}", seq);
        return Optional.of(checkpoint);
    }
}
