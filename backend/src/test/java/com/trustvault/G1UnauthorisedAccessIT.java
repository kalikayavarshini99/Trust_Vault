package com.trustvault;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.trustvault.support.ApiClient.Response;
import com.trustvault.support.IntegrationTestBase;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * G1: a user cannot reach a document that is not shared with them, by any route.
 * The test plays the examiner: sign in as an ordinary user and try documents never given.
 */
class G1UnauthorisedAccessIT extends IntegrationTestBase {

    private TestUser owner;
    private TestUser stranger;
    private UUID documentId;

    @BeforeEach
    void setUp() {
        owner = signUp("g1-owner");
        stranger = signUp("g1-stranger");
        documentId = uploadPdf(owner);
    }

    @Test
    void g1_01_strangerCannotReadMetadata() {
        Response response = stranger.api().get("/api/documents/" + documentId);
        assertThat(response.status()).isEqualTo(404);
        assertThat(securityEventCount(stranger.id(), documentId)).isEqualTo(1);
    }

    @Test
    void g1_02_strangerCannotView() {
        assertThat(stranger.api().get("/api/documents/" + documentId + "/view").status()).isEqualTo(404);
        assertThat(auditCount(stranger.id(), "VIEW", documentId)).isZero();
    }

    @Test
    void g1_03_strangerCannotDownload() {
        assertThat(stranger.api().get("/api/documents/" + documentId + "/download").status()).isEqualTo(404);
        assertThat(auditCount(stranger.id(), "DOWNLOAD", documentId)).isZero();
    }

    @Test
    void g1_04_anonymousCannotView() {
        assertThat(client().get("/api/documents/" + documentId + "/view").status()).isEqualTo(401);
    }

    @Test
    void g1_05_guessedIdLooksExactlyLikeAnUnsharedOne() {
        Response real = stranger.api().get("/api/documents/" + documentId + "/view");
        Response guessed = stranger.api().get("/api/documents/" + UUID.randomUUID() + "/view");
        assertThat(guessed.status()).isEqualTo(real.status()).isEqualTo(404);
        assertThat(guessed.json().get("error")).isEqualTo(real.json().get("error"));
        assertThat(guessed.json().get("message")).isEqualTo(real.json().get("message"));
    }

    @Test
    void g1_06_malformedIdsNeverCauseServerErrors() {
        for (String id : List.of("1", "1%20OR%201%3D1", "..%2F..%2Fetc%2Fpasswd", "%27%3B--", "null")) {
            Response response = stranger.api().get("/api/documents/" + id + "/view");
            assertThat(response.status()).as("id %s", id).isIn(400, 404);
        }
    }

    @Test
    void g1_07_listingsNeverIncludeOtherPeoplesDocuments() {
        assertThat(stranger.api().get("/api/documents/owned").text()).doesNotContain(documentId.toString());
        assertThat(stranger.api().get("/api/documents/shared").text()).doesNotContain(documentId.toString());
        assertThat(stranger.api().get("/api/documents/shared-by-me").text()).doesNotContain(documentId.toString());
    }

    @Test
    void g1_08_aShareOnOneDocumentGivesNothingOnAnother() {
        UUID sharedDoc = uploadPdf(owner);
        share(owner, sharedDoc, stranger, "DOWNLOAD");
        assertThat(stranger.api().get("/api/documents/" + sharedDoc + "/view").status()).isEqualTo(200);
        assertThat(stranger.api().get("/api/documents/" + documentId + "/view").status()).isEqualTo(404);
        assertThat(stranger.api().get("/api/documents/" + documentId + "/download").status()).isEqualTo(404);
    }

    @Test
    void g1_09_auditTrailsAreNotReadableByOthers() {
        assertThat(stranger.api().get("/api/documents/" + documentId + "/audit").status()).isEqualTo(404);
        assertThat(stranger.api().get("/api/admin/audit").status()).isEqualTo(403);
        assertThat(stranger.api().get("/api/admin/audit/verify").status()).isEqualTo(403);
    }

    @Test
    void g1_11_responsesNeverExposeStorageKeysOrPasswordHashes() {
        String owned = owner.api().get("/api/documents/owned").text();
        String detail = owner.api().get("/api/documents/" + documentId).text();
        String me = owner.api().get("/api/auth/me").text();
        for (String body : List.of(owned, detail, me)) {
            assertThat(body).doesNotContain("storageKey").doesNotContain("docs/").doesNotContain("passwordHash")
                    .doesNotContain("{bcrypt}");
        }
    }

    @Test
    void g1_12_ownerStillHasFullAccess() {
        assertThat(owner.api().get("/api/documents/" + documentId).status()).isEqualTo(200);
        assertThat(owner.api().get("/api/documents/" + documentId + "/view").status()).isEqualTo(200);
        assertThat(owner.api().get("/api/documents/" + documentId + "/download").status()).isEqualTo(200);
    }

    @Test
    void g1_13_clientSuppliedIdentityFieldsAreIgnoredOrRejected() {
        // There is no parameter that selects "whose" documents to list: the session decides.
        Response response = stranger.api().get("/api/documents/owned?ownerId=" + owner.id() + "&userId=" + owner.id());
        assertThat(response.status()).isEqualTo(200);
        assertThat(response.text()).doesNotContain(documentId.toString());
        Response bodyTrick = stranger.api().postJson("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", stranger.email(), "permission", "DOWNLOAD", "ownerId", owner.id().toString()));
        assertThat(bodyTrick.status()).isEqualTo(400);
    }
}
