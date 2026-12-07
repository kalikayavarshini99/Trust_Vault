package com.trustvault.document;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    /**
     * Reads a live document and holds a shared row lock (MySQL {@code FOR SHARE}) until the
     * transaction ends, so the document cannot be deleted while an access decision about it is
     * being made and recorded.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select d from Document d where d.id = :id and d.deletedAt is null")
    Optional<Document> lockForShare(@Param("id") UUID id);

    /** Exclusive lock ({@code FOR UPDATE}), used only by delete: waits for in-flight views to commit. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Document d where d.id = :id and d.deletedAt is null")
    Optional<Document> lockForUpdate(@Param("id") UUID id);

    Optional<Document> findByIdAndDeletedAtIsNull(UUID id);
}
