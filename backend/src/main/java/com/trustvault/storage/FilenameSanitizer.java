package com.trustvault.storage;

import java.util.Locale;

import com.trustvault.storage.FileSignatureValidator.DetectedType;

/**
 * Makes the client's filename safe to display and to put in a Content-Disposition header.
 * It is never used as a storage path. The extension is forced to match the real type, so a
 * PDF uploaded as "report.html" downloads as "report.html.pdf".
 */
public final class FilenameSanitizer {

    private static final int MAX_LENGTH = 255;

    private FilenameSanitizer() {
    }

    public static String sanitize(String original, DetectedType type) {
        String name = original == null ? "" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);              // drop any path: ../../etc/passwd.pdf -> passwd.pdf
        name = name.replaceAll("[\\p{Cntrl}\"<>|:*?]", "").strip();     // control and header-breaking characters
        while (name.startsWith(".")) {
            name = name.substring(1);                                   // no hidden or dot-only names
        }
        if (name.isBlank()) {
            name = "document";
        }
        String lower = name.toLowerCase(Locale.ROOT);
        boolean extensionMatches = lower.endsWith(type.extension())
                || (type == DetectedType.JPEG && lower.endsWith(".jpeg"));
        if (!extensionMatches) {
            name = name + type.extension();
        }
        if (name.length() > MAX_LENGTH) {
            String extension = type.extension();
            name = name.substring(0, MAX_LENGTH - extension.length()) + extension;
        }
        return name;
    }
}
