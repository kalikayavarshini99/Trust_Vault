package com.trustvault.audit;

/**
 * Outcome of walking the whole audit chain.
 *
 * <p>{@code firstFailure.reason} is one of GAP (an event is missing), BROKEN_LINK (order
 * changed or an event inserted), MODIFIED (content changed), FORGED (hash recomputed without
 * the HMAC key), HEAD_MISMATCH (head row disagrees with the last event), CHECKPOINT_MISMATCH
 * (history disagrees with an external checkpoint, or events after it were removed) and
 * CHECKPOINT_INVALID (a checkpoint's own seal is wrong).
 */
public record VerificationResult(boolean valid, long checkedCount, long headSeq, int checkpointsChecked,
        Failure firstFailure) {

    public record Failure(long seq, String reason, String detail) {
    }
}
