package com.trustvault.storage;

import java.nio.charset.StandardCharsets;

import com.trustvault.storage.FileSignatureValidator.DetectedType;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileValidationTest {

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void acceptedTypesAreDetectedFromTheirBytes() {
        assertThat(FileSignatureValidator.detect(bytes("%PDF-1.7\n"))).contains(DetectedType.PDF);
        assertThat(FileSignatureValidator.detect(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0}))
                .contains(DetectedType.PNG);
        assertThat(FileSignatureValidator.detect(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}))
                .contains(DetectedType.JPEG);
        assertThat(FileSignatureValidator.detect(bytes("hello, नमस्ते\n"))).contains(DetectedType.TEXT);
    }

    @Test
    void dangerousOrUnknownContentIsRejected() {
        assertThat(FileSignatureValidator.detect(new byte[] {'M', 'Z', (byte) 0x90, 0})).isEmpty();
        assertThat(FileSignatureValidator.detect(bytes("  <!DOCTYPE html><script>x</script>"))).isEmpty();
        assertThat(FileSignatureValidator.detect(bytes("<svg onload='alert(1)'/>"))).isEmpty();
        assertThat(FileSignatureValidator.detect(bytes("\uFEFF<html>"))).isEmpty();
        assertThat(FileSignatureValidator.detect(new byte[] {(byte) 0xC3, (byte) 0x28})).isEmpty();
        assertThat(FileSignatureValidator.detect(new byte[0])).isEmpty();
    }

    @Test
    void filenamesAreMadeSafe() {
        assertThat(FilenameSanitizer.sanitize("../../etc/passwd.pdf", DetectedType.PDF)).isEqualTo("passwd.pdf");
        assertThat(FilenameSanitizer.sanitize("C:\\Users\\a\\report.pdf", DetectedType.PDF)).isEqualTo("report.pdf");
        assertThat(FilenameSanitizer.sanitize("evil.html", DetectedType.PDF)).isEqualTo("evil.html.pdf");
        assertThat(FilenameSanitizer.sanitize("a\"b\r\nc<d>.pdf", DetectedType.PDF)).isEqualTo("abcd.pdf");
        assertThat(FilenameSanitizer.sanitize("...", DetectedType.PDF)).isEqualTo("document.pdf");
        assertThat(FilenameSanitizer.sanitize(null, DetectedType.TEXT)).isEqualTo("document.txt");
        assertThat(FilenameSanitizer.sanitize("p.JPEG", DetectedType.JPEG)).isEqualTo("p.JPEG");
        String longName = FilenameSanitizer.sanitize("x".repeat(400) + ".pdf", DetectedType.PDF);
        assertThat(longName).hasSize(255).endsWith(".pdf");
    }

    @Test
    void storageKeysAreRandomAndValidated() {
        assertThat(StorageKeys.newKey()).matches("docs/[0-9a-f-]{36}").isNotEqualTo(StorageKeys.newKey());
        assertThatThrownBy(() -> StorageKeys.requireValid("docs/../../etc/passwd"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
