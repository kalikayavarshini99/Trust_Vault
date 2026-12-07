package com.trustvault.audit;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CanonicalEncodingTest {

    @Test
    void metadataIsSortedEscapedAndRoundTrips() {
        Map<String, String> metadata = new HashMap<>();
        metadata.put("b", "x\"y\\z\n\u0001é");
        metadata.put("a", "1");
        String json = CanonicalJson.of(metadata);
        assertThat(json).isEqualTo("{\"a\":\"1\",\"b\":\"x\\\"y\\\\z\\n\\u0001é\"}");
        assertThat(CanonicalJson.parse(json)).isEqualTo(metadata);
        assertThat(CanonicalJson.of(Map.of())).isEqualTo("{}");
    }

    @Test
    void sameInputAlwaysGivesTheSameBytes() {
        UUID id = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        Instant time = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String one = CanonicalEventEncoder.encode(7, id, actor, AuditAction.LOGIN, null, time, "{}", "p");
        String two = CanonicalEventEncoder.encode(7, id, actor, AuditAction.LOGIN, null, time, "{}", "p");
        assertThat(one).isEqualTo(two);
    }

    @Test
    void lengthPrefixesStopFieldBoundaryShifting() {
        UUID id = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        Instant time = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String a = CanonicalEventEncoder.encode(1, id, actor, AuditAction.LOGIN, null, time, "{\"a\":\"1;2\"}", "p");
        String b = CanonicalEventEncoder.encode(1, id, actor, AuditAction.LOGIN, null, time, "{\"a\":\"1\"}", "2;p");
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void timeIsEncodedAtMicrosecondPrecision() {
        Instant withNanos = Instant.parse("2026-12-07T10:15:30.123456789Z");
        assertThat(CanonicalEventEncoder.toEpochMicros(withNanos))
                .isEqualTo(CanonicalEventEncoder.toEpochMicros(withNanos.truncatedTo(ChronoUnit.MICROS)));
    }
}
