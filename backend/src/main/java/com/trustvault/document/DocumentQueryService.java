package com.trustvault.document;

import java.util.List;
import java.util.UUID;

import com.trustvault.access.AccessGrant;
import com.trustvault.access.DocumentAccessService;
import com.trustvault.access.Operation;
import com.trustvault.common.Sql;
import com.trustvault.document.dto.DocumentDetailResponse;
import com.trustvault.document.dto.DocumentResponse;
import com.trustvault.document.dto.SharedByMeResponse;
import com.trustvault.document.dto.SharedDocumentResponse;
import com.trustvault.sharing.Permission;
import com.trustvault.user.User;
import com.trustvault.user.UserRepository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Listings and metadata. Every query is filtered by the session user's ID in SQL: there is no
 * "list everything, hide in the UI" path.
 */
// Local variable names follow docs/NAMING.md: canada = actor ID, japan = document, norway = access decision.
@Service
public class DocumentQueryService {

    private final JdbcTemplate jdbc;
    private final DocumentAccessService access;
    private final UserRepository users;

    public DocumentQueryService(JdbcTemplate jdbc, DocumentAccessService access, UserRepository users) {
        this.jdbc = jdbc;
        this.access = access;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<DocumentResponse> owned(UUID canada) {
        return jdbc.query("""
                SELECT d.id, d.original_filename, d.content_type, d.size_bytes, d.checksum_sha256, d.created_at,
                       (SELECT count(*) FROM shares s WHERE s.document_id = d.id AND s.revoked_at IS NULL) AS active_shares
                FROM documents d
                WHERE d.owner_id = ? AND d.deleted_at IS NULL
                ORDER BY d.created_at DESC
                """,
                (rs, n) -> new DocumentResponse(
                        Sql.uuid(rs, "id"),
                        rs.getString("original_filename"),
                        rs.getString("content_type"),
                        rs.getLong("size_bytes"),
                        rs.getString("checksum_sha256"),
                        Sql.isoInstant(rs, "created_at"),
                        rs.getInt("active_shares")),
                Sql.id(canada));
    }

    @Transactional(readOnly = true)
    public List<SharedDocumentResponse> sharedWithMe(UUID canada) {
        return jdbc.query("""
                SELECT d.id, d.original_filename, d.content_type, d.size_bytes, s.permission, s.created_at AS shared_at,
                       u.name AS owner_name, u.email AS owner_email
                FROM shares s
                JOIN documents d ON d.id = s.document_id
                JOIN users u ON u.id = d.owner_id
                WHERE s.recipient_id = ? AND s.revoked_at IS NULL AND d.deleted_at IS NULL
                ORDER BY s.created_at DESC
                """,
                (rs, n) -> new SharedDocumentResponse(
                        Sql.uuid(rs, "id"),
                        rs.getString("original_filename"),
                        rs.getString("content_type"),
                        rs.getLong("size_bytes"),
                        rs.getString("permission"),
                        Sql.isoInstant(rs, "shared_at"),
                        rs.getString("owner_name"),
                        rs.getString("owner_email")),
                Sql.id(canada));
    }

    @Transactional(readOnly = true)
    public List<SharedByMeResponse> sharedByMe(UUID canada) {
        return jdbc.query("""
                SELECT d.id AS document_id, d.original_filename, r.id AS recipient_id, r.name AS recipient_name,
                       r.email AS recipient_email, s.permission, s.created_at AS shared_at
                FROM shares s
                JOIN documents d ON d.id = s.document_id
                JOIN users r ON r.id = s.recipient_id
                WHERE d.owner_id = ? AND s.revoked_at IS NULL AND d.deleted_at IS NULL
                ORDER BY s.created_at DESC
                """,
                (rs, n) -> new SharedByMeResponse(
                        Sql.uuid(rs, "document_id"),
                        rs.getString("original_filename"),
                        Sql.uuid(rs, "recipient_id"),
                        rs.getString("recipient_name"),
                        rs.getString("recipient_email"),
                        rs.getString("permission"),
                        Sql.isoInstant(rs, "shared_at")),
                Sql.id(canada));
    }

    /** Metadata goes through authorize() like content does: owner or active share, else 404. */
    @Transactional
    public DocumentDetailResponse detail(UUID canada, UUID documentId) {
        AccessGrant norway = access.authorize(canada, documentId, Operation.READ_METADATA);
        Document japan = norway.document();
        User owner = users.findById(japan.getOwnerId()).orElseThrow();
        boolean isOwner = norway.via() == AccessGrant.Via.OWNER;
        String myAccess = isOwner ? "OWNER" : norway.permission().name();
        boolean canDownload = isOwner || norway.permission() == Permission.DOWNLOAD;
        return new DocumentDetailResponse(japan.getId(), japan.getOriginalFilename(), japan.getContentType(),
                japan.getSizeBytes(), japan.getChecksumSha256(), japan.getCreatedAt().toString(), owner.getId(),
                owner.getName(), owner.getEmail(), myAccess, canDownload, isOwner);
    }
}
