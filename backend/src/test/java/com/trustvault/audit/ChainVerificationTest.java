package com.trustvault.audit;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit tests of the verification algorithm on in-memory chains (no database needed). */
class ChainVerificationTest {

    private static final byte[] KEY = "unit-test-key-of-at-least-32-bytes!!".getBytes(StandardCharsets.UTF_8);

    private static String mac(String data) {
        return AuditCrypto.hmacSha256Hex(KEY, data);
    }

    private static List<AuditEvent> chain(int length) {
        List<AuditEvent> events = new ArrayList<>();
        String prev = ChainVerification.GENESIS;
        UUID actor = UUID.randomUUID();
        UUID document = UUID.randomUUID();
        for (int seq = 1; seq <= length; seq++) {
            AuditAction action = seq == 1 ? AuditAction.LOGIN : AuditAction.VIEW;
            UUID doc = action == AuditAction.LOGIN ? null : document;
            Instant time = Instant.parse("2026-12-07T10:00:00Z").plusNanos(seq * 1_234_567L).truncatedTo(ChronoUnit.MICROS);
            String metadata = CanonicalJson.of(Map.of("n", Integer.toString(seq)));
            UUID id = UUID.randomUUID();
            String hash = AuditCrypto.sha256Hex(CanonicalEventEncoder.encode(seq, id, actor, action, doc, time, metadata, prev));
            events.add(new AuditEvent(seq, id, actor, action, doc, time, metadata, prev, hash, mac(hash)));
            prev = hash;
        }
        return events;
    }

    private static VerificationResult verify(List<AuditEvent> events, List<Checkpoint> checkpoints, long headSeq,
            String headHash) {
        ChainVerification verification = new ChainVerification(ChainVerificationTest::mac, checkpoints);
        events.forEach(verification::accept);
        return verification.finish(headSeq, headHash);
    }

    private static Checkpoint checkpoint(AuditEvent event) {
        return new Checkpoint(event.seq(), event.eventHash(), Instant.now(),
                mac(Checkpoint.macInput(event.seq(), event.eventHash())));
    }

    private static AuditEvent withMetadata(AuditEvent e, String metadata) {
        return new AuditEvent(e.seq(), e.id(), e.actorId(), e.action(), e.documentId(), e.occurredAt(), metadata,
                e.prevHash(), e.eventHash(), e.eventMac());
    }

    private static AuditEvent withSeq(AuditEvent e, long seq) {
        return new AuditEvent(seq, e.id(), e.actorId(), e.action(), e.documentId(), e.occurredAt(), e.metadata(),
                e.prevHash(), e.eventHash(), e.eventMac());
    }

    @Test
    void intactChainIsValid() {
        List<AuditEvent> events = chain(10);
        VerificationResult result = verify(events, List.of(checkpoint(events.get(4))), 10, events.get(9).eventHash());
        assertThat(result.valid()).isTrue();
        assertThat(result.checkedCount()).isEqualTo(10);
        assertThat(result.checkpointsChecked()).isEqualTo(1);
    }

    @Test
    void emptyChainIsValid() {
        assertThat(verify(List.of(), List.of(), 0, ChainVerification.GENESIS).valid()).isTrue();
    }

    @Test
    void modifiedEventIsDetected() {
        List<AuditEvent> events = chain(10);
        events.set(2, withMetadata(events.get(2), "{\"n\":\"tampered\"}"));
        VerificationResult result = verify(events, List.of(), 10, events.get(9).eventHash());
        assertThat(result.firstFailure().reason()).isEqualTo("MODIFIED");
        assertThat(result.firstFailure().seq()).isEqualTo(3);
    }

    @Test
    void deletedEventIsDetected() {
        List<AuditEvent> events = chain(10);
        String head = events.get(9).eventHash();
        events.remove(3);
        assertThat(verify(events, List.of(), 10, head).firstFailure()).extracting("reason", "seq").containsExactly("GAP", 4L);
    }

    @Test
    void reorderedEventsAreDetected() {
        List<AuditEvent> events = chain(10);
        AuditEvent fifth = events.get(4);
        AuditEvent sixth = events.get(5);
        events.set(4, withSeq(sixth, 5));
        events.set(5, withSeq(fifth, 6));
        assertThat(verify(events, List.of(), 10, events.get(9).eventHash()).firstFailure())
                .extracting("reason", "seq").containsExactly("BROKEN_LINK", 5L);
    }

    @Test
    void rewriteWithoutTheKeyIsForged() {
        List<AuditEvent> events = chain(10);
        List<AuditEvent> rewritten = new ArrayList<>(events.subList(0, 2));
        String prev = events.get(1).eventHash();
        for (int i = 2; i < 10; i++) {
            AuditEvent e = events.get(i);
            String metadata = i == 2 ? "{\"n\":\"rewritten\"}" : e.metadata();
            String hash = AuditCrypto.sha256Hex(CanonicalEventEncoder.encode(e.seq(), e.id(), e.actorId(), e.action(),
                    e.documentId(), e.occurredAt(), metadata, prev));
            rewritten.add(new AuditEvent(e.seq(), e.id(), e.actorId(), e.action(), e.documentId(), e.occurredAt(),
                    metadata, prev, hash, e.eventMac()));
            prev = hash;
        }
        assertThat(verify(rewritten, List.of(), 10, prev).firstFailure())
                .extracting("reason", "seq").containsExactly("FORGED", 3L);
    }

    @Test
    void rewriteWithTheKeyIsCaughtByTheExternalCheckpoint() {
        List<AuditEvent> events = chain(10);
        List<AuditEvent> rewritten = new ArrayList<>(events.subList(0, 2));
        String prev = events.get(1).eventHash();
        for (int i = 2; i < 10; i++) {
            AuditEvent e = events.get(i);
            String metadata = i == 2 ? "{\"n\":\"rewritten\"}" : e.metadata();
            String hash = AuditCrypto.sha256Hex(CanonicalEventEncoder.encode(e.seq(), e.id(), e.actorId(), e.action(),
                    e.documentId(), e.occurredAt(), metadata, prev));
            rewritten.add(new AuditEvent(e.seq(), e.id(), e.actorId(), e.action(), e.documentId(), e.occurredAt(),
                    metadata, prev, hash, mac(hash)));
            prev = hash;
        }
        assertThat(verify(rewritten, List.of(checkpoint(events.get(4))), 10, prev).firstFailure())
                .extracting("reason", "seq").containsExactly("CHECKPOINT_MISMATCH", 5L);
    }

    @Test
    void truncatedTailIsDetected() {
        List<AuditEvent> events = chain(10);
        List<AuditEvent> truncated = events.subList(0, 8);
        assertThat(verify(truncated, List.of(checkpoint(events.get(9))), 8, events.get(7).eventHash()).firstFailure())
                .extracting("reason", "seq").containsExactly("CHECKPOINT_MISMATCH", 10L);
        assertThat(verify(truncated, List.of(), 10, events.get(9).eventHash()).firstFailure())
                .extracting("reason").isEqualTo("HEAD_MISMATCH");
    }

    @Test
    void forgedCheckpointIsRejected() {
        List<AuditEvent> events = chain(10);
        Checkpoint forged = new Checkpoint(5, events.get(4).eventHash(), Instant.now(), "00".repeat(32));
        assertThat(verify(events, List.of(forged), 10, events.get(9).eventHash()).firstFailure())
                .extracting("reason").isEqualTo("CHECKPOINT_INVALID");
    }

    @Test
    void checkpointRoundTrips() {
        AuditEvent last = chain(3).get(2);
        Checkpoint original = checkpoint(last);
        assertThat(Checkpoint.parse(original.serialize())).isEqualTo(original);
    }
}
