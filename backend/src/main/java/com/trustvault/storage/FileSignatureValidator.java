package com.trustvault.storage;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

/**
 * Decides a file's type from its first bytes, never from the client's filename or
 * Content-Type header. Only types a browser can show safely are accepted: HTML and SVG are
 * refused because, served from TrustVault's own origin, they could run script.
 */
public final class FileSignatureValidator {

    public enum DetectedType {
        PDF("application/pdf", ".pdf"),
        PNG("image/png", ".png"),
        JPEG("image/jpeg", ".jpg"),
        TEXT("text/plain", ".txt");

        private final String mimeType;
        private final String extension;

        DetectedType(String mimeType, String extension) {
            this.mimeType = mimeType;
            this.extension = extension;
        }

        public String mimeType() {
            return mimeType;
        }

        public String extension() {
            return extension;
        }
    }

    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final String[] MARKUP_STARTS = {"<!doctype", "<html", "<svg", "<?xml", "<script", "<head", "<body"};

    private FileSignatureValidator() {
    }

    public static Optional<DetectedType> detect(byte[] data) {
        if (data == null || data.length == 0) {
            return Optional.empty();
        }
        if (startsWith(data, PDF_MAGIC)) {
            return Optional.of(DetectedType.PDF);
        }
        if (startsWith(data, PNG_MAGIC)) {
            return Optional.of(DetectedType.PNG);
        }
        if (startsWith(data, JPEG_MAGIC)) {
            return Optional.of(DetectedType.JPEG);
        }
        if (isPlainText(data)) {
            return Optional.of(DetectedType.TEXT);
        }
        return Optional.empty();
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /** Valid UTF-8, no NUL bytes (binaries), and not an HTML/SVG/XML document. */
    private static boolean isPlainText(byte[] data) {
        for (byte b : data) {
            if (b == 0) {
                return false;
            }
        }
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data))
                    .toString();
        } catch (CharacterCodingException e) {
            return false;
        }
        String head = text.stripLeading();
        if (head.startsWith("﻿")) {
            head = head.substring(1).stripLeading();
        }
        head = head.substring(0, Math.min(head.length(), 32)).toLowerCase(Locale.ROOT);
        for (String markup : MARKUP_STARTS) {
            if (head.startsWith(markup)) {
                return false;
            }
        }
        return true;
    }
}
