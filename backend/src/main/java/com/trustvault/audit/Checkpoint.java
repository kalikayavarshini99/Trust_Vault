package com.trustvault.audit;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * A copy of the chain head (sequence number and hash) written to write-once storage outside
 * the database. Rewriting audit history then also requires changing these, which the app
 * role cannot do (S3 Object Lock in production, create-only files locally).
 */
public record Checkpoint(long seq, String eventHash, Instant createdAt, String mac) {

    private static final String HEADER = "tv-checkpoint-v1";

    /** The data the checkpoint's own MAC covers. */
    public static String macInput(long seq, String eventHash) {
        return "checkpoint|" + seq + "|" + eventHash;
    }

    public String objectName() {
        return String.format("checkpoint-%012d.txt", seq);
    }

    public String serialize() {
        return HEADER + "\nseq=" + seq + "\neventHash=" + eventHash + "\ncreatedAt=" + createdAt + "\nmac=" + mac + "\n";
    }

    public static Checkpoint parse(String text) {
        String[] lines = text.strip().split("\n");
        if (lines.length == 0 || !HEADER.equals(lines[0].strip())) {
            throw new IllegalArgumentException("Not a TrustVault checkpoint");
        }
        Map<String, String> fields = new HashMap<>();
        for (int i = 1; i < lines.length; i++) {
            int eq = lines[i].indexOf('=');
            if (eq > 0) {
                fields.put(lines[i].substring(0, eq).strip(), lines[i].substring(eq + 1).strip());
            }
        }
        return new Checkpoint(Long.parseLong(fields.get("seq")), fields.get("eventHash"),
                Instant.parse(fields.get("createdAt")), fields.get("mac"));
    }
}
