package com.trustvault;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import com.trustvault.access.ContentService;
import com.trustvault.access.ContentStreamer;
import com.trustvault.access.Operation;
import com.trustvault.access.PreparedContent;
import com.trustvault.support.ApiClient;
import com.trustvault.support.ApiClient.Response;
import com.trustvault.support.IntegrationTestBase;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** G2: once the owner revokes, every path to the document is refused straight away. */
class G2RevocationIT extends IntegrationTestBase {

    @Autowired
    private ContentService contentService;

    @Autowired
    private ContentStreamer contentStreamer;

    private TestUser owner;
    private TestUser viewer;
    private TestUser downloader;
    private UUID documentId;

    @BeforeEach
    void setUp() {
        owner = signUp("g2-owner");
        viewer = signUp("g2-viewer");
        downloader = signUp("g2-downloader");
        documentId = uploadPdf(owner);
        share(owner, documentId, viewer, "VIEW");
        share(owner, documentId, downloader, "DOWNLOAD");
    }

    @Test
    void g2_01_viewWorksThenStopsImmediatelyAfterRevoke() {
        String viewUrl = "/api/documents/" + documentId + "/view";
        assertThat(viewer.api().get(viewUrl).status()).isEqualTo(200);
        revoke(owner, documentId, viewer);
        assertThat(viewer.api().get(viewUrl).status()).isEqualTo(404);
        assertThat(viewer.api().get("/api/documents/" + documentId).status()).isEqualTo(404);
        assertThat(auditCount(viewer.id(), "VIEW", documentId)).isEqualTo(1);
        assertThat(auditCount(owner.id(), "REVOKE", documentId)).isEqualTo(1);
    }

    @Test
    void g2_02_downloadWorksThenStopsImmediatelyAfterRevoke() {
        String downloadUrl = "/api/documents/" + documentId + "/download";
        assertThat(downloader.api().get(downloadUrl).status()).isEqualTo(200);
        revoke(owner, documentId, downloader);
        assertThat(downloader.api().get(downloadUrl).status()).isEqualTo(404);
        assertThat(downloader.api().get("/api/documents/" + documentId + "/view").status()).isEqualTo(404);
    }

    @Test
    void g2_03_replayingTheExactEarlierRequestFromAnotherClientFails() {
        String downloadUrl = "/api/documents/" + documentId + "/download";
        assertThat(downloader.api().get(downloadUrl).status()).isEqualTo(200);
        Map<String, String> savedCookies = downloader.api().cookies();

        revoke(owner, documentId, downloader);

        ApiClient replay = client();
        replay.replaceCookies(savedCookies);   // same session, same URL, same document ID
        assertThat(replay.get(downloadUrl).status()).isEqualTo(404);
        assertThat(auditCount(downloader.id(), "DOWNLOAD", documentId)).isEqualTo(1);
    }

    @Test
    void g2_04_revokedDocumentDisappearsFromSharedWithMe() {
        assertThat(viewer.api().get("/api/documents/shared").text()).contains(documentId.toString());
        revoke(owner, documentId, viewer);
        assertThat(viewer.api().get("/api/documents/shared").text()).doesNotContain(documentId.toString());
    }

    @Test
    void g2_05_revokingTwiceIsANoOpWithOneEvent() {
        revoke(owner, documentId, viewer);
        Response second = owner.api().delete("/api/documents/" + documentId + "/shares/" + viewer.id());
        assertThat(second.status()).isEqualTo(404);
        assertThat(auditCount(owner.id(), "REVOKE", documentId)).isEqualTo(1);
    }

    @Test
    void g2_06_reSharingCreatesANewGrantAndKeepsHistory() {
        revoke(owner, documentId, viewer);
        share(owner, documentId, viewer, "VIEW");
        assertThat(viewer.api().get("/api/documents/" + documentId + "/view").status()).isEqualTo(200);
        Long rows = jdbc.queryForObject("SELECT count(*) FROM shares WHERE document_id = ? AND recipient_id = ?",
                Long.class, uuid(documentId), uuid(viewer.id()));
        Long active = jdbc.queryForObject(
                "SELECT count(*) FROM shares WHERE document_id = ? AND recipient_id = ? AND revoked_at IS NULL",
                Long.class, uuid(documentId), uuid(viewer.id()));
        assertThat(rows).isEqualTo(2);
        assertThat(active).isEqualTo(1);
    }

    @Test
    void g2_08_aTransferAlreadyRunningIsCutOffAfterRevoke() throws IOException {
        // About 1 MB of text: the streamer re-checks access every 64 KiB in tests.
        byte[] big = "TrustVault confidential line of text.\n".repeat(28_000).getBytes(StandardCharsets.UTF_8);
        UUID bigDocument = upload(owner, "big.txt", big);
        share(owner, bigDocument, downloader, "DOWNLOAD");

        // Authorised and audited, exactly as the download endpoint does before streaming...
        PreparedContent prepared = contentService.prepare(downloader.id(), bigDocument, Operation.DOWNLOAD);
        // ...then the owner revokes while the bytes are still to be sent.
        revoke(owner, bigDocument, downloader);

        ByteArrayOutputStream received = new ByteArrayOutputStream();
        assertThatThrownBy(() -> contentStreamer.stream(prepared, received))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("Access ended");
        assertThat(received.size()).isLessThan(big.length).isLessThanOrEqualTo(65_536 + 8_192);
    }
}
