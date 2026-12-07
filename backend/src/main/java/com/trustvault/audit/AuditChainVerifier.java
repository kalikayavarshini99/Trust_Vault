package com.trustvault.audit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Walks the whole chain and the external checkpoints; see {@link ChainVerification}. */
@Service
public class AuditChainVerifier {

    private final AuditRepository auditRepository;
    private final AnchorStore anchorStore;
    private final AuditKey auditKey;

    public AuditChainVerifier(AuditRepository auditRepository, AnchorStore anchorStore, AuditKey auditKey) {
        this.auditRepository = auditRepository;
        this.anchorStore = anchorStore;
        this.auditKey = auditKey;
    }

    /** REPEATABLE_READ: the events and the head row are read from one consistent snapshot. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public VerificationResult verify() {
        ChainVerification verification;
        try {
            verification = new ChainVerification(auditKey::mac, anchorStore.readAll());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read audit checkpoints", e);
        }
        Map<String, Object> head = auditRepository.head();
        auditRepository.forEachInOrder(verification::accept);
        return verification.finish(((Number) head.get("last_seq")).longValue(),
                ((String) head.get("last_hash")).strip());
    }
}
