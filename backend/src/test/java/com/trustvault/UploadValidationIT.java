package com.trustvault;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import com.trustvault.support.ApiClient.Response;
import com.trustvault.support.IntegrationTestBase;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Upload validation and private storage. */
class UploadValidationIT extends IntegrationTestBase {

    @Test
    void validPdfIsStoredPrivatelyUnderARandomKey() throws IOException {
        TestUser owner = signUp("upload");
        String name = "quarterly-" + UUID.randomUUID().toString().substring(0, 6) + ".pdf";
        Response response = owner.api().upload("/api/documents", name, "application/pdf", pdf("hello"));
        assertThat(response.status()).isEqualTo(201);
        assertThat(response.json()).containsEntry("fileName", name).containsEntry("contentType", "application/pdf")
                .doesNotContainKey("storageKey");

        String key = jdbc.queryForObject("SELECT storage_key FROM documents WHERE id = ?", String.class,
                uuid(response.id()));
        assertThat(key).matches("docs/[0-9a-f-]{36}").doesNotContain(name);
        try (Stream<Path> files = Files.walk(storageDir())) {
            List<String> names = files.map(p -> p.getFileName().toString()).toList();
            assertThat(names).doesNotContain(name);
        }
        assertThat(auditCount(owner.id(), "UPLOAD", response.id())).isEqualTo(1);
    }

    @Test
    void typeComesFromTheBytesNotTheNameOrHeader() {
        TestUser owner = signUp("upload-type");
        byte[] windowsExecutable = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0};
        assertThat(owner.api().upload("/api/documents", "invoice.pdf", "application/pdf", windowsExecutable).status())
                .isEqualTo(415);
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" onload=\"alert(1)\"/>".getBytes(StandardCharsets.UTF_8);
        assertThat(owner.api().upload("/api/documents", "logo.png", "image/png", svg).status()).isEqualTo(415);
        byte[] html = "<!DOCTYPE html><script>fetch('/api/documents/owned')</script>".getBytes(StandardCharsets.UTF_8);
        assertThat(owner.api().upload("/api/documents", "notes.txt", "text/plain", html).status()).isEqualTo(415);
    }

    @Test
    void oversizedAndEmptyFilesAreRejected() {
        TestUser owner = signUp("upload-size");
        byte[] elevenMegabytes = new byte[11 * 1024 * 1024];
        System.arraycopy("%PDF-".getBytes(StandardCharsets.US_ASCII), 0, elevenMegabytes, 0, 5);
        assertThat(owner.api().upload("/api/documents", "huge.pdf", "application/pdf", elevenMegabytes).status())
                .isEqualTo(413);
        assertThat(owner.api().upload("/api/documents", "empty.pdf", "application/pdf", new byte[0]).status())
                .isEqualTo(400);
    }

    @Test
    void pathTraversalInTheFilenameIsNeutralised() {
        TestUser owner = signUp("upload-path");
        Response response = owner.api().upload("/api/documents", "../../etc/passwd.pdf", "application/pdf", pdf("x"));
        assertThat(response.status()).isEqualTo(201);
        assertThat(response.json()).containsEntry("fileName", "passwd.pdf");
    }

    @Test
    void misleadingExtensionIsCorrected() {
        TestUser owner = signUp("upload-ext");
        Response response = owner.api().upload("/api/documents", "page.html", "text/html", pdf("x"));
        assertThat(response.status()).isEqualTo(201);
        assertThat(response.json()).containsEntry("fileName", "page.html.pdf").containsEntry("contentType", "application/pdf");
    }

    @Test
    void duplicateFilenamesBecomeSeparateDocuments() {
        TestUser owner = signUp("upload-dup");
        UUID first = upload(owner, "same.pdf", pdf("one"));
        UUID second = upload(owner, "same.pdf", pdf("two"));
        assertThat(first).isNotEqualTo(second);
        Long keys = jdbc.queryForObject("SELECT count(DISTINCT storage_key) FROM documents WHERE id IN (?, ?)",
                Long.class, uuid(first), uuid(second));
        assertThat(keys).isEqualTo(2);
    }
}
