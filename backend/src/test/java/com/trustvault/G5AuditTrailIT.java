package com.trustvault;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import com.trustvault.support.ApiClient.Response;
import com.trustvault.support.IntegrationTestBase;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * G5 (completeness): every successful action writes exactly one event with actor, action,
 * document and time; refused actions write none; concurrent writers still produce one
 * gapless, verifiable chain. Tamper detection is in {@link AuditTamperDetectionIT}.
 */
class G5AuditTrailIT extends IntegrationTestBase {

    private Map<String, Object> lastEvent() {
        return jdbc.queryForMap("SELECT actor_id, action, document_id, occurred_at FROM audit_events "
                + "ORDER BY seq DESC LIMIT 1");
    }

    private void expectExactlyOneEvent(String action, UUID actor, UUID document, Supplier<Response> call, int status) {
        long before = auditCount();
        Response response = call.get();
        assertThat(response.status()).as(action + ": " + response.text()).isEqualTo(status);
        assertThat(auditCount() - before).as("events written by " + action).isEqualTo(1);
        Map<String, Object> event = lastEvent();
        assertThat(event.get("action")).isEqualTo(action);
        assertThat(event.get("actor_id")).isEqualTo(uuid(actor));
        assertThat(event.get("document_id")).isEqualTo(uuid(document));
        assertThat(event.get("occurred_at")).isNotNull();
    }

    private void expectNoEvent(String what, Supplier<Response> call, int status) {
        long before = auditCount();
        assertThat(call.get().status()).as(what).isEqualTo(status);
        assertThat(auditCount() - before).as("events written by refused " + what).isZero();
    }

    @Test
    void g5_01_eachSuccessfulActionWritesExactlyOneEvent() {
        TestUser owner = signUp("g5-owner");
        TestUser recipient = signUp("g5-recipient");

        expectExactlyOneEvent("LOGIN", owner.id(), null, () -> owner.api().login(owner.email(), PASSWORD), 200);

        long before = auditCount();
        UUID documentId = uploadPdf(owner);
        assertThat(auditCount() - before).isEqualTo(1);
        assertThat(lastEvent().get("action")).isEqualTo("UPLOAD");

        expectExactlyOneEvent("SHARE", owner.id(), documentId, () -> owner.api().postJson(
                "/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", recipient.email(), "permission", "DOWNLOAD")), 201);
        expectExactlyOneEvent("VIEW", recipient.id(), documentId,
                () -> recipient.api().get("/api/documents/" + documentId + "/view"), 200);
        expectExactlyOneEvent("DOWNLOAD", recipient.id(), documentId,
                () -> recipient.api().get("/api/documents/" + documentId + "/download"), 200);
        expectExactlyOneEvent("REVOKE", owner.id(), documentId,
                () -> owner.api().delete("/api/documents/" + documentId + "/shares/" + recipient.id()), 204);
        expectExactlyOneEvent("DELETE", owner.id(), documentId,
                () -> owner.api().delete("/api/documents/" + documentId), 204);
    }

    @Test
    void g5_02_refusedActionsWriteNoEvents() {
        TestUser owner = signUp("g5-refused-owner");
        TestUser viewer = signUp("g5-refused-viewer");
        TestUser stranger = signUp("g5-refused-stranger");
        UUID documentId = uploadPdf(owner);
        share(owner, documentId, viewer, "VIEW");

        expectNoEvent("bad login", () -> client().login(owner.email(), "Wrong-Password-1234"), 401);
        expectNoEvent("stranger view", () -> stranger.api().get("/api/documents/" + documentId + "/view"), 404);
        expectNoEvent("view-only download", () -> viewer.api().get("/api/documents/" + documentId + "/download"), 403);
        expectNoEvent("duplicate share", () -> owner.api().postJson("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", viewer.email(), "permission", "VIEW")), 409);
        expectNoEvent("revoke without share", () -> owner.api().delete(
                "/api/documents/" + documentId + "/shares/" + stranger.id()), 404);
        expectNoEvent("bad upload", () -> owner.api().upload("/api/documents", "x.exe", "application/pdf",
                new byte[] {'M', 'Z', 0, 1}), 415);
    }

    @Test
    void g5_03_ownerReadsTheirTrailAndAdminVerifiesTheChain() {
        TestUser owner = signUp("g5-reader");
        UUID documentId = uploadPdf(owner);
        Response trail = owner.api().get("/api/documents/" + documentId + "/audit");
        assertThat(trail.status()).isEqualTo(200);
        assertThat(trail.text()).contains("UPLOAD").contains(owner.email());

        TestUser admin = signInAdmin();
        Response verify = admin.api().get("/api/admin/audit/verify");
        assertThat(verify.status()).isEqualTo(200);
        assertThat(verify.json()).containsEntry("valid", true);
        assertThat(admin.api().get("/api/admin/audit").status()).isEqualTo(200);
    }

    @Test
    void g5_04_noEndpointCanEditOrDeleteEvents() {
        TestUser admin = signInAdmin();
        TestUser owner = signUp("g5-noedit");
        UUID documentId = uploadPdf(owner);
        assertThat(admin.api().delete("/api/admin/audit").status()).isEqualTo(405);
        assertThat(admin.api().put("/api/admin/audit", Map.of("seq", 1)).status()).isEqualTo(405);
        assertThat(owner.api().delete("/api/documents/" + documentId + "/audit").status()).isEqualTo(405);
        assertThat(owner.api().put("/api/documents/" + documentId + "/audit", Map.of()).status()).isEqualTo(405);
    }

    @Test
    void g5_09_concurrentWritersProduceOneGaplessValidChain() throws Exception {
        TestUser owner = signUp("g5-burst-owner");
        UUID documentId = uploadPdf(owner);
        List<TestUser> readers = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            TestUser reader = signUp("g5-burst-" + i);
            share(owner, documentId, reader, "VIEW");
            readers.add(reader);
        }
        long before = auditCount();
        Long maxSeqBefore = jdbc.queryForObject("SELECT max(seq) FROM audit_events", Long.class);

        ExecutorService pool = Executors.newFixedThreadPool(10);
        List<Future<Integer>> results = new ArrayList<>();
        for (TestUser reader : readers) {
            for (int i = 0; i < 10; i++) {
                results.add(pool.submit(() -> reader.api().get("/api/documents/" + documentId + "/view").status()));
            }
        }
        for (Future<Integer> result : results) {
            assertThat(result.get(60, TimeUnit.SECONDS)).isEqualTo(200);
        }
        pool.shutdown();

        assertThat(auditCount() - before).isEqualTo(100);
        Map<String, Object> range = jdbc.queryForMap(
                "SELECT min(seq) AS lo, max(seq) AS hi, count(*) AS n FROM audit_events WHERE seq > ?", maxSeqBefore);
        long lo = ((Number) range.get("lo")).longValue();
        long hi = ((Number) range.get("hi")).longValue();
        assertThat(hi - lo + 1).isEqualTo(((Number) range.get("n")).longValue());   // no gaps

        TestUser admin = signInAdmin();
        assertThat(admin.api().get("/api/admin/audit/verify").json()).containsEntry("valid", true);
    }
}
