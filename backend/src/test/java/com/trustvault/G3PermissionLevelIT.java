package com.trustvault;

import java.util.Map;
import java.util.UUID;

import com.trustvault.audit.AuditCrypto;
import com.trustvault.support.ApiClient.Response;
import com.trustvault.support.IntegrationTestBase;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** G3: VIEW cannot download; only the owner changes sharing; enforced on the server. */
class G3PermissionLevelIT extends IntegrationTestBase {

    private TestUser owner;
    private TestUser viewer;
    private TestUser downloader;
    private UUID documentId;
    private byte[] content;

    @BeforeEach
    void setUp() {
        owner = signUp("g3-owner");
        viewer = signUp("g3-viewer");
        downloader = signUp("g3-downloader");
        content = pdf("permission-levels-" + UUID.randomUUID());
        documentId = upload(owner, "levels.pdf", content);
        share(owner, documentId, viewer, "VIEW");
        share(owner, documentId, downloader, "DOWNLOAD");
    }

    @Test
    void g3_01_viewRecipientCanOpenInline() {
        Response response = viewer.api().get("/api/documents/" + documentId + "/view");
        assertThat(response.status()).isEqualTo(200);
        assertThat(response.header("Content-Disposition")).startsWith("inline");
        assertThat(response.body()).isEqualTo(content);
        assertThat(auditCount(viewer.id(), "VIEW", documentId)).isEqualTo(1);
    }

    @Test
    void g3_02_viewRecipientCannotCallTheDownloadEndpoint() {
        Response response = viewer.api().get("/api/documents/" + documentId + "/download");
        assertThat(response.status()).isEqualTo(403);
        assertThat(response.text()).doesNotContain("%PDF");
        assertThat(auditCount(viewer.id(), "DOWNLOAD", documentId)).isZero();
        assertThat(securityEventCount(viewer.id(), documentId)).isEqualTo(1);
    }

    @Test
    void g3_03_downloadRecipientCanViewAndDownloadTheExactBytes() {
        Response view = downloader.api().get("/api/documents/" + documentId + "/view");
        Response download = downloader.api().get("/api/documents/" + documentId + "/download");
        assertThat(view.status()).isEqualTo(200);
        assertThat(download.status()).isEqualTo(200);
        assertThat(download.header("Content-Disposition")).startsWith("attachment");
        assertThat(AuditCrypto.sha256Hex(download.body())).isEqualTo(AuditCrypto.sha256Hex(content));
    }

    @Test
    void g3_04_recipientCannotReshare() {
        TestUser friend = signUp("g3-friend");
        Response response = downloader.api().postJson("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", friend.email(), "permission", "VIEW"));
        assertThat(response.status()).isEqualTo(403);
        assertThat(friend.api().get("/api/documents/" + documentId + "/view").status()).isEqualTo(404);
    }

    @Test
    void g3_05_viewRecipientCannotUpgradeThemselves() {
        Response upgrade = viewer.api().postJson("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", viewer.email(), "permission", "DOWNLOAD"));
        assertThat(upgrade.status()).isEqualTo(403);
        Response revokeSelf = viewer.api().delete("/api/documents/" + documentId + "/shares/" + viewer.id());
        assertThat(revokeSelf.status()).isEqualTo(403);
        assertThat(viewer.api().get("/api/documents/" + documentId + "/download").status()).isEqualTo(403);
    }

    @Test
    void g3_06_contentResponsesAreNotCacheableOrSniffable() {
        Response response = downloader.api().get("/api/documents/" + documentId + "/download");
        assertThat(response.header("Cache-Control")).contains("no-store");
        assertThat(response.header("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.header("Accept-Ranges")).isNull();
    }

    @Test
    void g3_07_headIsRefusedAndRangeStillCountsAsOneFullView() {
        assertThat(viewer.api().head("/api/documents/" + documentId + "/view").status()).isEqualTo(405);
        assertThat(auditCount(viewer.id(), "VIEW", documentId)).isZero();

        Response ranged = viewer.api().get("/api/documents/" + documentId + "/view", Map.of("Range", "bytes=0-9"));
        assertThat(ranged.status()).isEqualTo(200);
        assertThat(ranged.body()).hasSize(content.length);
        assertThat(auditCount(viewer.id(), "VIEW", documentId)).isEqualTo(1);
    }
}
