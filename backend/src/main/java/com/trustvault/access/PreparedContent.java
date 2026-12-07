package com.trustvault.access;

import java.io.InputStream;
import java.util.UUID;

/** An authorised, audited file ready to stream. Produced only by {@link ContentService#prepare}. */
public record PreparedContent(UUID documentId, UUID actorId, Operation operation, String fileName,
        String contentType, long sizeBytes, InputStream stream) {
}
