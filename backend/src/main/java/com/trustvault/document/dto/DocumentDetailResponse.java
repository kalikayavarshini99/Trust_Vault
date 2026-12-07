package com.trustvault.document.dto;

import java.util.UUID;

/**
 * Metadata plus what the caller may do. The UI uses {@code canDownload} / {@code canManage}
 * only to choose which buttons to show; the server checks again on every request.
 */
public record DocumentDetailResponse(UUID id, String fileName, String contentType, long sizeBytes,
        String checksumSha256, String createdAt, UUID ownerId, String ownerName, String ownerEmail, String myAccess,
        boolean canDownload, boolean canManage) {
}
