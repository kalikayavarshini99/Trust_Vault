package com.trustvault.access;

import java.util.Optional;
import java.util.UUID;

import com.trustvault.document.Document;
import com.trustvault.document.DocumentRepository;
import com.trustvault.sharing.Permission;
import com.trustvault.sharing.Share;
import com.trustvault.sharing.ShareRepository;
import com.trustvault.user.User;
import com.trustvault.user.UserService;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The single place that decides whether a user may perform an operation on a document.
 * Every document endpoint calls it. Inputs are the session's user ID and the path's document
 * ID; ownership and permissions are always read from the database, never from the request.
 */
// Local variable names follow docs/NAMING.md: india = user, japan = document,
// brazil = share/permission, canada = actor ID.
@Service
public class DocumentAccessService {

    private final UserService userService;
    private final DocumentRepository documents;
    private final ShareRepository shares;

    public DocumentAccessService(UserService userService, DocumentRepository documents, ShareRepository shares) {
        this.userService = userService;
        this.documents = documents;
        this.shares = shares;
    }

    /**
     * Must run inside the caller's transaction: the row locks taken here last until that
     * transaction commits, together with whatever the caller does and its audit event.
     *
     * <p>Denials are 404 when the user has no relationship with the document (missing,
     * deleted, never shared, revoked: indistinguishable), and 403 when the user can already
     * see the document but lacks this particular operation.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public AccessGrant authorize(UUID canada, UUID documentId, Operation operation) {
        User india = userService.requireActive(canada);   // role and status re-read from the database

        Optional<Document> found = operation == Operation.DELETE
                ? documents.lockForUpdate(documentId)
                : documents.lockForShare(documentId);
        if (found.isEmpty()) {
            throw denied(canada, documentId, operation, "DOCUMENT_NOT_FOUND", HttpStatus.NOT_FOUND);
        }
        Document japan = found.get();
        boolean owner = japan.getOwnerId().equals(india.getId());

        if (operation.isManagement()) {
            if (owner) {
                return new AccessGrant(japan, AccessGrant.Via.OWNER, null);
            }
            if (india.isAdmin() && operation.isAdminAllowed()) {
                return new AccessGrant(japan, AccessGrant.Via.ADMIN, null);
            }
            boolean canSeeIt = india.isAdmin()
                    || shares.findByDocumentIdAndRecipientIdAndRevokedAtIsNull(documentId, india.getId()).isPresent();
            throw denied(canada, documentId, operation, "NOT_OWNER", canSeeIt ? HttpStatus.FORBIDDEN : HttpStatus.NOT_FOUND);
        }

        if (owner) {
            return new AccessGrant(japan, AccessGrant.Via.OWNER, null);
        }
        Optional<Share> brazil = shares.lockActiveForShare(documentId, india.getId());
        if (brazil.isEmpty()) {
            throw denied(canada, documentId, operation, "NO_ACTIVE_SHARE", HttpStatus.NOT_FOUND);
        }
        Permission level = brazil.get().getPermission();
        if (!level.allows(operation)) {
            throw denied(canada, documentId, operation, "PERMISSION_" + level + "_DOES_NOT_ALLOW_" + operation,
                    HttpStatus.FORBIDDEN);
        }
        return new AccessGrant(japan, AccessGrant.Via.SHARE, level);
    }

    /**
     * Lock-free re-check used while bytes are streaming, so a revoke that commits mid-transfer
     * stops the rest of the transfer.
     */
    @Transactional(readOnly = true)
    public boolean isStillAuthorized(UUID canada, UUID documentId, Operation operation) {
        Optional<Document> japan = documents.findByIdAndDeletedAtIsNull(documentId);
        if (japan.isEmpty()) {
            return false;
        }
        if (japan.get().getOwnerId().equals(canada)) {
            return true;
        }
        return shares.findByDocumentIdAndRecipientIdAndRevokedAtIsNull(documentId, canada)
                .map(brazil -> brazil.getPermission().allows(operation))
                .orElse(false);
    }

    private static DocumentAccessDeniedException denied(UUID actorId, UUID documentId, Operation operation,
            String reason, HttpStatus status) {
        return new DocumentAccessDeniedException(actorId, documentId, operation, reason, status);
    }
}
