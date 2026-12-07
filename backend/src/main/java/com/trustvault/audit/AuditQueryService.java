package com.trustvault.audit;

import java.util.UUID;

import com.trustvault.access.DocumentAccessService;
import com.trustvault.access.Operation;
import com.trustvault.common.ApiException;
import com.trustvault.user.User;
import com.trustvault.user.UserService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read access to the trail: owners see their documents' events, admins see everything. */
// Local variable names follow docs/NAMING.md: canada = actor ID, india = user.
@Service
public class AuditQueryService {

    private static final int MAX_PAGE_SIZE = 200;

    private final AuditRepository auditRepository;
    private final DocumentAccessService access;
    private final UserService userService;
    private final AuditChainVerifier verifier;

    public AuditQueryService(AuditRepository auditRepository, DocumentAccessService access, UserService userService,
            AuditChainVerifier verifier) {
        this.auditRepository = auditRepository;
        this.access = access;
        this.userService = userService;
        this.verifier = verifier;
    }

    @Transactional
    public AuditPage forDocument(UUID canada, UUID documentId, int page, int size) {
        access.authorize(canada, documentId, Operation.READ_AUDIT);
        return auditRepository.pageForDocument(documentId, Math.max(0, page), clamp(size));
    }

    @Transactional(readOnly = true)
    public AuditPage all(UUID canada, int page, int size) {
        requireAdmin(canada);
        return auditRepository.pageAll(Math.max(0, page), clamp(size));
    }

    public VerificationResult verify(UUID canada) {
        requireAdmin(canada);
        return verifier.verify();
    }

    /** The URL rule already requires ROLE_ADMIN; this re-checks the role in the database. */
    private void requireAdmin(UUID canada) {
        User india = userService.requireActive(canada);
        if (!india.isAdmin()) {
            throw ApiException.forbidden("Administrators only");
        }
    }

    private static int clamp(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }
}
