package com.trustvault.audit;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

import com.trustvault.common.JsonText;

/**
 * Deterministic JSON for audit metadata: a flat object of string values, keys sorted,
 * no whitespace. The same map always produces the same bytes, so its hash is stable.
 * Stored as text exactly as hashed (never jsonb, which would reorder keys).
 */
public final class CanonicalJson {

    private CanonicalJson() {
    }

    public static String of(Map<String, String> values) {
        StringBuilder out = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> entry : new TreeMap<>(values == null ? Map.of() : values).entrySet()) {
            if (!first) {
                out.append(',');
            }
            first = false;
            out.append(JsonText.quote(entry.getKey())).append(':').append(JsonText.quote(entry.getValue()));
        }
        return out.append('}').toString();
    }

    /** Parses the flat objects produced by {@link #of}; used only for display. */
    public static Map<String, String> parse(String json) {
        Map<String, String> result = new LinkedHashMap<>();
        if (json == null) {
            return result;
        }
        Parser parser = new Parser(json);
        parser.expect('{');
        if (parser.peek() == '}') {
            return result;
        }
        while (true) {
            String key = parser.string();
            parser.expect(':');
            String value = parser.string();
            result.put(key, value);
            char next = parser.next();
            if (next == '}') {
                return result;
            }
            if (next != ',') {
                throw new IllegalArgumentException("Unexpected character in metadata: " + next);
            }
        }
    }

    private static final class Parser {
        private final String text;
        private int pos;

        Parser(String text) {
            this.text = text;
        }

        char peek() {
            return text.charAt(pos);
        }

        char next() {
            return text.charAt(pos++);
        }

        void expect(char c) {
            if (next() != c) {
                throw new IllegalArgumentException("Expected '" + c + "' at " + (pos - 1));
            }
        }

        String string() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (true) {
                char c = next();
                if (c == '"') {
                    return out.toString();
                }
                if (c != '\\') {
                    out.append(c);
                    continue;
                }
                char escaped = next();
                switch (escaped) {
                    case '"' -> out.append('"');
                    case '\\' -> out.append('\\');
                    case '/' -> out.append('/');
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    case 'u' -> {
                        out.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
                        pos += 4;
                    }
                    default -> throw new IllegalArgumentException("Bad escape \\" + escaped);
                }
            }
        }
    }
}
