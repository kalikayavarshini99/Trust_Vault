package com.trustvault.audit;

import java.util.Map;
import java.util.UUID;

/** An audit event as shown in the UI: with actor and document names, without the MAC. */
public record AuditEventView(long seq, UUID id, UUID actorId, String actorEmail, String actorName, String action,
        UUID documentId, String documentName, String occurredAt, Map<String, String> metadata, String prevHash,
        String eventHash) {
}
