package com.trustvault.sharing;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.trustvault.access.AccessGrant;
import com.trustvault.access.DocumentAccessService;
import com.trustvault.access.Operation;
import com.trustvault.audit.AuditAction;
import com.trustvault.audit.AuditService;
import com.trustvault.common.ApiException;
import com.trustvault.common.Emails;
import com.trustvault.common.Sql;
import com.trustvault.document.Document;
import com.trustvault.sharing.dto.ShareRequest;
import com.trustvault.sharing.dto.ShareResponse;
import com.trustvault.user.User;
import com.trustvault.user.UserRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Share, list and revoke. Each method starts with authorize(): only the owner may share; the
 * owner or an admin may revoke and list. The share row and its audit event commit together.
 */
// Local variable names follow docs/NAMING.md: canada = actor ID, norway = access decision,
// japan = document, italy = recipient, brazil = share, thailand = share being revoked.
@Service
public class SharingService {

    private final DocumentAccessService access;
    private final ShareRepository shares;
    private final UserRepository users;
    private final AuditService audit;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public SharingService(DocumentAccessService access, ShareRepository shares, UserRepository users,
            AuditService audit, JdbcTemplate jdbc, Clock clock) {
        this.access = access;
        this.shares = shares;
        this.users = users;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional
    public ShareResponse share(UUID canada, UUID documentId, ShareRequest request) {
        AccessGrant norway = access.authorize(canada, documentId, Operation.SHARE);
        Document japan = norway.document();

        User italy = users.findByEmail(Emails.normalize(request.recipientEmail()))
                .filter(User::isActive)
                .orElseThrow(() -> ApiException.notFound("No registered user has that email"));
        if (italy.getId().equals(japan.getOwnerId())) {
            throw ApiException.badRequest("You already own this document");
        }
        if (shares.existsByDocumentIdAndRecipientIdAndRevokedAtIsNull(japan.getId(), italy.getId())) {
            throw ApiException.conflict("This user already has access. Revoke it first to change the level.");
        }

        Share brazil;
        try {
            // The owner stored on the share is the document's owner from the database, not the caller.
            brazil = shares.saveAndFlush(new Share(japan.getId(), japan.getOwnerId(), italy.getId(),
                    request.permission(), clock.instant()));
        } catch (DataIntegrityViolationException concurrentDuplicate) {
            throw ApiException.conflict("This user already has access. Revoke it first to change the level.");
        }

        audit.append(canada, AuditAction.SHARE, japan.getId(), Map.of(
                "recipientId", italy.getId().toString(),
                "recipientEmail", italy.getEmail(),
                "permission", brazil.getPermission().name()));

        return new ShareResponse(brazil.getId(), japan.getId(), italy.getId(), italy.getName(), italy.getEmail(),
                brazil.getPermission().name(), brazil.getCreatedAt().toString(), null, "ACTIVE");
    }

    /**
     * Ends the recipient's active share. The share row is locked FOR UPDATE, so a view that is
     * being authorised right now finishes (and is audited) first; every later request is denied.
     */
    @Transactional
    public void revoke(UUID canada, UUID documentId, UUID recipientId) {
        AccessGrant norway = access.authorize(canada, documentId, Operation.REVOKE);
        Share thailand = shares.lockActiveForUpdate(documentId, recipientId)
                .orElseThrow(() -> ApiException.notFound("No active share for that user"));
        thailand.revoke(clock.instant(), canada);
        shares.saveAndFlush(thailand);
        audit.append(canada, AuditAction.REVOKE, documentId, Map.of(
                "recipientId", recipientId.toString(),
                "permission", thailand.getPermission().name(),
                "via", norway.via().name()));
    }

    /** Active and revoked shares, newest first: the owner's view of who has had access. */
    @Transactional
    public List<ShareResponse> list(UUID canada, UUID documentId) {
        access.authorize(canada, documentId, Operation.LIST_SHARES);
        return jdbc.query("""
                SELECT s.id, s.document_id, s.recipient_id, u.name, u.email, s.permission, s.created_at, s.revoked_at
                FROM shares s JOIN users u ON u.id = s.recipient_id
                WHERE s.document_id = ?
                ORDER BY s.created_at DESC
                """,
                (rs, n) -> {
                    String revoked = Sql.isoInstant(rs, "revoked_at");
                    return new ShareResponse(
                            Sql.uuid(rs, "id"),
                            Sql.uuid(rs, "document_id"),
                            Sql.uuid(rs, "recipient_id"),
                            rs.getString("name"),
                            rs.getString("email"),
                            rs.getString("permission"),
                            Sql.isoInstant(rs, "created_at"),
                            revoked,
                            revoked == null ? "ACTIVE" : "REVOKED");
                },
                Sql.id(documentId));
    }
}
