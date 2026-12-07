package com.trustvault.audit;

import java.util.UUID;

import com.trustvault.auth.TrustVaultPrincipal;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only. There is deliberately no PUT, PATCH or DELETE for audit events anywhere. */
// Local variable names follow docs/NAMING.md: india = signed-in user.
@RestController
public class AuditController {

    private final AuditQueryService auditQueries;

    public AuditController(AuditQueryService auditQueries) {
        this.auditQueries = auditQueries;
    }

    @GetMapping("/api/documents/{documentId}/audit")
    public AuditPage forDocument(@PathVariable UUID documentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal TrustVaultPrincipal india) {
        return auditQueries.forDocument(india.id(), documentId, page, size);
    }

    @GetMapping("/api/admin/audit")
    public AuditPage all(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal TrustVaultPrincipal india) {
        return auditQueries.all(india.id(), page, size);
    }

    @GetMapping("/api/admin/audit/verify")
    public VerificationResult verify(@AuthenticationPrincipal TrustVaultPrincipal india) {
        return auditQueries.verify(india.id());
    }
}
