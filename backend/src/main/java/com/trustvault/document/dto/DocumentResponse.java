package com.trustvault.document.dto;

import java.util.UUID;

import com.trustvault.document.Document;

/** Returned after upload and in "My documents". Never includes the storage key. */
public record DocumentResponse(UUID id, String fileName, String contentType, long sizeBytes, String checksumSha256,
        String createdAt, int activeShares) {

    public static DocumentResponse from(Document document, int activeShares) {
        return new DocumentResponse(document.getId(), document.getOriginalFilename(), document.getContentType(),
                document.getSizeBytes(), document.getChecksumSha256(), document.getCreatedAt().toString(),
                activeShares);
    }
}
