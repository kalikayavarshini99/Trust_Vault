package com.trustvault;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.trustvault.audit.AuditChainVerifier;
import com.trustvault.support.IntegrationTestBase;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * G2-07: many views racing one revoke. Whatever the timing, the audit chain must never show a
 * VIEW by the recipient after the REVOKE, every 200 must have exactly one VIEW event, and
 * every request after the revoke must be refused.
 */
class RevocationConcurrencyIT extends IntegrationTestBase {

    @Autowired
    private AuditChainVerifier verifier;

    @Test
    void g2_07_viewsRacingARevokeAreOrderedBeforeItOrRefused() throws Exception {
        TestUser owner = signUp("race-owner");
        TestUser viewer = signUp("race-viewer");
        UUID documentId = uploadPdf(owner);
        share(owner, documentId, viewer, "VIEW");
        String viewUrl = "/api/documents/" + documentId + "/view";

        int requests = 40;
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < requests; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return viewer.api().get(viewUrl).status();
            }));
        }
        start.countDown();
        Thread.sleep(15);
        revoke(owner, documentId, viewer);

        int ok = 0;
        for (Future<Integer> result : results) {
            int status = result.get(60, TimeUnit.SECONDS);
            assertThat(status).isIn(200, 404);
            if (status == 200) {
                ok++;
            }
        }
        pool.shutdown();

        assertThat(auditCount(viewer.id(), "VIEW", documentId)).isEqualTo(ok);
        Long revokeSeq = jdbc.queryForObject(
                "SELECT seq FROM audit_events WHERE document_id = ? AND action = 'REVOKE'", Long.class, uuid(documentId));
        Long viewsAfterRevoke = jdbc.queryForObject(
                "SELECT count(*) FROM audit_events WHERE document_id = ? AND actor_id = ? AND action = 'VIEW' AND seq > ?",
                Long.class, uuid(documentId), uuid(viewer.id()), revokeSeq);
        assertThat(viewsAfterRevoke).isZero();

        assertThat(viewer.api().get(viewUrl).status()).isEqualTo(404);
        assertThat(verifier.verify().valid()).isTrue();
    }
}
