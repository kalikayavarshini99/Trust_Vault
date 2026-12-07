package com.trustvault.document.dto;

import java.util.UUID;

/** A row in "Shared by me": one active outgoing share. */
public record SharedByMeResponse(UUID documentId, String fileName, UUID recipientId, String recipientName,
        String recipientEmail, String permission, String sharedAt) {
}
