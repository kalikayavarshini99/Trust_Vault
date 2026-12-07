package com.trustvault.sharing;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One grant of access. Active while {@code revokedAt} is null. Revoked rows are kept as
 * history; re-sharing creates a new row.
 */
@Entity
@Table(name = "shares")
public class Share {

    // UUIDs are stored as CHAR(36) text in MySQL. The table's generated column
    // active_marker (see V1__core_schema.sql) is deliberately not mapped: MySQL computes it.
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "document_id", nullable = false, updatable = false, length = 36)
    private UUID documentId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "owner_id", nullable = false, updatable = false, length = 36)
    private UUID ownerId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "recipient_id", nullable = false, updatable = false, length = 36)
    private UUID recipientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 16)
    private Permission permission;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "revoked_by", length = 36)
    private UUID revokedBy;

    protected Share() {
        // for JPA
    }

    public Share(UUID documentId, UUID ownerId, UUID recipientId, Permission permission, Instant createdAt) {
        this.documentId = documentId;
        this.ownerId = ownerId;
        this.recipientId = recipientId;
        this.permission = permission;
        this.createdAt = createdAt;
    }

    public void revoke(Instant when, UUID by) {
        this.revokedAt = when;
        this.revokedBy = by;
    }

    public boolean isActive() {
        return revokedAt == null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getDocumentId() {
        return documentId;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public UUID getRecipientId() {
        return recipientId;
    }

    public Permission getPermission() {
        return permission;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public UUID getRevokedBy() {
        return revokedBy;
    }
}
