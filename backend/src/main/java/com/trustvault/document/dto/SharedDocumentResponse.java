package com.trustvault.document.dto;

import java.util.UUID;

/** A row in "Shared with me": only documents with an active share to the caller. */
public record SharedDocumentResponse(UUID id, String fileName, String contentType, long sizeBytes, String permission,
        String sharedAt, String ownerName, String ownerEmail) {
}
