package com.trustvault;

import java.util.Map;
import java.util.UUID;

import com.trustvault.support.ApiClient.Response;
import com.trustvault.support.IntegrationTestBase;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** G4: only the owner (or an admin, where allowed) can share, revoke or delete. */
class G4OwnerOnlyIT extends IntegrationTestBase {

    private TestUser owner;
    private TestUser recipient;
    private TestUser other;
    private TestUser stranger;
    private UUID documentId;

    @BeforeEach
    void setUp() {
        owner = signUp("g4-owner");
        recipient = signUp("g4-recipient");
        other = signUp("g4-other");
        stranger = signUp("g4-stranger");
        documentId = uploadPdf(owner);
        share(owner, documentId, recipient, "DOWNLOAD");
        share(owner, documentId, other, "VIEW");
    }

    @Test
    void g4_01_strangerCannotShare() {
        Response response = stranger.api().postJson("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", stranger.email(), "permission", "DOWNLOAD"));
        assertThat(response.status()).isEqualTo(404);
        assertThat(stranger.api().get("/api/documents/" + documentId + "/view").status()).isEqualTo(404);
    }

    @Test
    void g4_02_recipientCannotShare() {
        Response response = recipient.api().postJson("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", stranger.email(), "permission", "VIEW"));
        assertThat(response.status()).isEqualTo(403);
    }

    @Test
    void g4_03_recipientCannotRevokeSomeoneElse() {
        Response response = recipient.api().delete("/api/documents/" + documentId + "/shares/" + other.id());
        assertThat(response.status()).isEqualTo(403);
        assertThat(other.api().get("/api/documents/" + documentId + "/view").status()).isEqualTo(200);
    }

    @Test
    void g4_04_nonOwnersCannotDelete() {
        assertThat(recipient.api().delete("/api/documents/" + documentId).status()).isEqualTo(403);
        assertThat(stranger.api().delete("/api/documents/" + documentId).status()).isEqualTo(404);
        Long deleted = jdbc.queryForObject("SELECT count(*) FROM documents WHERE id = ? AND deleted_at IS NOT NULL",
                Long.class, uuid(documentId));
        assertThat(deleted).isZero();
    }

    @Test
    void g4_05_ownerIdInTheBodyIsRejected() {
        Response asRecipient = recipient.api().postJson("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", stranger.email(), "permission", "VIEW", "ownerId", recipient.id().toString()));
        assertThat(asRecipient.status()).isEqualTo(400);
        Response asOwner = owner.api().postJson("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", stranger.email(), "permission", "VIEW", "ownerId", stranger.id().toString()));
        assertThat(asOwner.status()).isEqualTo(400);
        assertThat(stranger.api().get("/api/documents/" + documentId + "/view").status()).isEqualTo(404);
    }

    @Test
    void g4_06_ownerCannotShareWithThemselves() {
        Response response = owner.api().postJson("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", owner.email(), "permission", "VIEW"));
        assertThat(response.status()).isEqualTo(400);
    }

    @Test
    void g4_07_adminCanRevokeAndTheEventNamesTheAdmin() {
        TestUser admin = signInAdmin();
        Response response = admin.api().delete("/api/documents/" + documentId + "/shares/" + recipient.id());
        assertThat(response.status()).isEqualTo(204);
        assertThat(auditCount(admin.id(), "REVOKE", documentId)).isEqualTo(1);
        assertThat(recipient.api().get("/api/documents/" + documentId + "/download").status()).isEqualTo(404);
    }

    @Test
    void g4_08_adminGetsNoContentAccessAndCannotShareOthersDocuments() {
        TestUser admin = signInAdmin();
        assertThat(admin.api().get("/api/documents/" + documentId + "/view").status()).isEqualTo(404);
        Response share = admin.api().postJson("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", stranger.email(), "permission", "VIEW"));
        assertThat(share.status()).isEqualTo(403);
    }

    @Test
    void g4_09_duplicateActiveShareIsRejected() {
        Response duplicate = owner.api().postJson("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", recipient.email(), "permission", "VIEW"));
        assertThat(duplicate.status()).isEqualTo(409);
    }

    @Test
    void g4_10_ownerDeleteRemovesAccessForEveryone() {
        assertThat(owner.api().delete("/api/documents/" + documentId).status()).isEqualTo(204);
        assertThat(owner.api().get("/api/documents/" + documentId).status()).isEqualTo(404);
        assertThat(recipient.api().get("/api/documents/" + documentId + "/download").status()).isEqualTo(404);
        assertThat(recipient.api().get("/api/documents/shared").text()).doesNotContain(documentId.toString());
        assertThat(auditCount(owner.id(), "DELETE", documentId)).isEqualTo(1);
    }
}
