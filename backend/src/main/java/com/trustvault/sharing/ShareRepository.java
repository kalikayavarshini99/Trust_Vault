package com.trustvault.sharing;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShareRepository extends JpaRepository<Share, UUID> {

    /**
     * The recipient's active share, locked FOR SHARE until the view or download transaction
     * commits. A revoke (which updates the row) has to wait, so an access decision and its
     * audit event can never land after the REVOKE that should have stopped them.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select s from Share s where s.documentId = :documentId and s.recipientId = :recipientId "
            + "and s.revokedAt is null")
    Optional<Share> lockActiveForShare(@Param("documentId") UUID documentId, @Param("recipientId") UUID recipientId);

    /** Used by revoke: exclusive lock (FOR UPDATE) on the share being ended. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Share s where s.documentId = :documentId and s.recipientId = :recipientId "
            + "and s.revokedAt is null")
    Optional<Share> lockActiveForUpdate(@Param("documentId") UUID documentId, @Param("recipientId") UUID recipientId);

    Optional<Share> findByDocumentIdAndRecipientIdAndRevokedAtIsNull(UUID documentId, UUID recipientId);

    boolean existsByDocumentIdAndRecipientIdAndRevokedAtIsNull(UUID documentId, UUID recipientId);
}
