package com.trustvault.audit;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * The exact bytes an audit event's hash is computed over.
 *
 * <p>Each field is written as {@code <UTF-8 byte length>:<value>;} in a fixed order, so no
 * value can shift a field boundary (a '|' or a quote inside metadata changes nothing).
 * The previous event's hash is one of the fields: that is what chains the events.
 * Time is an integer count of microseconds since the epoch, the precision of MySQL's
 * DATETIME(6), so a value read back from the database re-encodes to the same bytes.
 */
public final class CanonicalEventEncoder {

    public static final String VERSION = "tv-audit-v1";

    private CanonicalEventEncoder() {
    }

    public static String encode(long seq, UUID id, UUID actorId, AuditAction action, UUID documentId,
            Instant occurredAt, String metadataJson, String prevHash) {
        StringBuilder out = new StringBuilder(256);
        field(out, VERSION);
        field(out, Long.toString(seq));
        field(out, id.toString());
        field(out, actorId.toString());
        field(out, action.name());
        field(out, documentId == null ? "" : documentId.toString());
        field(out, Long.toString(toEpochMicros(occurredAt)));
        field(out, metadataJson);
        field(out, prevHash);
        return out.toString();
    }

    public static long toEpochMicros(Instant instant) {
        return ChronoUnit.MICROS.between(Instant.EPOCH, instant);
    }

    private static void field(StringBuilder out, String value) {
        out.append(value.getBytes(StandardCharsets.UTF_8).length).append(':').append(value).append(';');
    }
}
