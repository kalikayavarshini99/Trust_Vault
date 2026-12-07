package com.trustvault.access;

import java.util.UUID;

import com.trustvault.common.ApiException;

import org.springframework.http.HttpStatus;

/**
 * Thrown by {@link DocumentAccessService#authorize}. The client sees only the status and a
 * generic message; the reason is kept for {@code security_events} and the logs.
 */
public class DocumentAccessDeniedException extends ApiException {

    private final UUID actorId;
    private final UUID documentId;
    private final Operation operation;
    private final String reason;

    public DocumentAccessDeniedException(UUID actorId, UUID documentId, Operation operation, String reason,
            HttpStatus status) {
        super(status, status == HttpStatus.FORBIDDEN ? "FORBIDDEN" : "NOT_FOUND", messageFor(operation, status));
        this.actorId = actorId;
        this.documentId = documentId;
        this.operation = operation;
        this.reason = reason;
    }

    private static String messageFor(Operation operation, HttpStatus status) {
        if (status != HttpStatus.FORBIDDEN) {
            // Identical for "missing", "deleted", "never shared" and "revoked": a probe learns nothing.
            return "Document not found";
        }
        return switch (operation) {
            case DOWNLOAD -> "Your access does not include download";
            case SHARE, REVOKE, DELETE, LIST_SHARES, READ_AUDIT -> "Only the document owner can do this";
            default -> "You do not have access to this document";
        };
    }

    public UUID actorId() {
        return actorId;
    }

    public UUID documentId() {
        return documentId;
    }

    public Operation operation() {
        return operation;
    }

    public String reason() {
        return reason;
    }
}
