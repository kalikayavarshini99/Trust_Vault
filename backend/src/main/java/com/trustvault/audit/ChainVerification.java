package com.trustvault.audit;

import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.UnaryOperator;

/**
 * The verification algorithm, kept free of Spring and SQL so it can be unit-tested directly.
 * Feed events in ascending {@code seq} order with {@link #accept}, then call {@link #finish}.
 * It stops at the first failure.
 */
public final class ChainVerification {

    public static final String GENESIS = "0".repeat(64);

    private final UnaryOperator<String> mac;
    private final Map<Long, Checkpoint> checkpoints = new TreeMap<>();
    private VerificationResult.Failure failure;
    private long expectedSeq = 1;
    private String expectedPrev = GENESIS;
    private long checked;
    private long lastSeq;
    private String lastHash = GENESIS;
    private int checkpointsMatched;

    /**
     * @param mac         HMAC-SHA256 with the server key, as lower-case hex
     * @param checkpoints external checkpoints; each must carry a valid seal of its own
     */
    public ChainVerification(UnaryOperator<String> mac, Collection<Checkpoint> checkpoints) {
        this.mac = mac;
        for (Checkpoint checkpoint : checkpoints) {
            String expected = mac.apply(Checkpoint.macInput(checkpoint.seq(), checkpoint.eventHash()));
            if (!AuditCrypto.sameHex(expected, checkpoint.mac())) {
                fail(checkpoint.seq(), "CHECKPOINT_INVALID", "The external checkpoint's seal is invalid");
                return;
            }
            this.checkpoints.put(checkpoint.seq(), checkpoint);
        }
    }

    public void accept(AuditEvent event) {
        if (failure != null) {
            return;
        }
        if (event.seq() != expectedSeq) {
            fail(expectedSeq, "GAP", "Expected event " + expectedSeq + " but the next stored event is " + event.seq());
            return;
        }
        if (!AuditCrypto.sameHex(event.prevHash(), expectedPrev)) {
            fail(event.seq(), "BROKEN_LINK", "prev_hash does not equal the previous event's hash");
            return;
        }
        if (!AuditCrypto.sameHex(AuditCrypto.sha256Hex(event.canonical()), event.eventHash())) {
            fail(event.seq(), "MODIFIED", "The stored fields no longer match the event hash");
            return;
        }
        if (!AuditCrypto.sameHex(mac.apply(event.eventHash()), event.eventMac())) {
            fail(event.seq(), "FORGED", "The event seal (HMAC) is invalid");
            return;
        }
        Checkpoint checkpoint = checkpoints.get(event.seq());
        if (checkpoint != null) {
            if (!AuditCrypto.sameHex(checkpoint.eventHash(), event.eventHash())) {
                fail(event.seq(), "CHECKPOINT_MISMATCH", "The event differs from the external checkpoint");
                return;
            }
            checkpointsMatched++;
        }
        checked++;
        lastSeq = event.seq();
        lastHash = event.eventHash();
        expectedSeq = event.seq() + 1;
        expectedPrev = event.eventHash();
    }

    public VerificationResult finish(long headSeq, String headHash) {
        if (failure == null && (headSeq != lastSeq || !AuditCrypto.sameHex(headHash, lastHash))) {
            fail(headSeq, "HEAD_MISMATCH", "The chain head says " + headSeq + " but the last valid event is " + lastSeq);
        }
        if (failure == null) {
            for (Checkpoint checkpoint : checkpoints.values()) {
                if (checkpoint.seq() > lastSeq) {
                    fail(checkpoint.seq(), "CHECKPOINT_MISMATCH", "Events up to " + checkpoint.seq()
                            + " were checkpointed, but the chain ends at " + lastSeq);
                    break;
                }
            }
        }
        return new VerificationResult(failure == null, checked, headSeq, checkpointsMatched, failure);
    }

    private void fail(long seq, String reason, String detail) {
        if (failure == null) {
            failure = new VerificationResult.Failure(seq, reason, detail);
        }
    }
}
