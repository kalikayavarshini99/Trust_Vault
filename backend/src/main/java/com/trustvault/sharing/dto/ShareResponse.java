package com.trustvault.sharing.dto;

import java.util.UUID;

public record ShareResponse(UUID shareId, UUID documentId, UUID recipientId, String recipientName,
        String recipientEmail, String permission, String createdAt, String revokedAt, String status) {
}
