package com.trustvault.audit;

import java.time.Instant;
import java.util.UUID;

/** One stored row of {@code audit_events}, exactly as hashed. */
public record AuditEvent(long seq, UUID id, UUID actorId, AuditAction action, UUID documentId, Instant occurredAt,
        String metadata, String prevHash, String eventHash, String eventMac) {

    public String canonical() {
        return CanonicalEventEncoder.encode(seq, id, actorId, action, documentId, occurredAt, metadata, prevHash);
    }
}
