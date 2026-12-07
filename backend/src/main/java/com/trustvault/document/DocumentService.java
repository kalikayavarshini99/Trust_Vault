package com.trustvault.document;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.trustvault.access.AccessGrant;
import com.trustvault.access.DocumentAccessService;
import com.trustvault.access.Operation;
import com.trustvault.audit.AuditAction;
import com.trustvault.audit.AuditCrypto;
import com.trustvault.audit.AuditService;
import com.trustvault.common.ApiException;
import com.trustvault.config.TrustVaultProperties;
import com.trustvault.document.dto.DocumentResponse;
import com.trustvault.storage.FileSignatureValidator;
import com.trustvault.storage.FileSignatureValidator.DetectedType;
import com.trustvault.storage.FileStorage;
import com.trustvault.storage.FilenameSanitizer;
import com.trustvault.storage.StorageKeys;
import com.trustvault.user.UserService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * Upload and delete. Storage and database cannot share one transaction, so each operation
 * orders them to fail safe:
 * <ul>
 *   <li>Upload: write the object first, then the row + UPLOAD event in one transaction. If the
 *       transaction fails, delete the object. An object with no row is unreachable anyway.</li>
 *   <li>Delete: mark the row deleted + DELETE event in one transaction, then remove the object.
 *       If removal fails, the object is still unreachable because the row is marked deleted.</li>
 * </ul>
 */
// Local variable names follow docs/NAMING.md: kenya = upload bytes, sweden = validation result,
// australia = file metadata, japan = document, norway = access decision, france = timestamp.
@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private final DocumentRepository documents;
    private final DocumentAccessService access;
    private final FileStorage storage;
    private final AuditService audit;
    private final UserService userService;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final long maxUploadBytes;

    public DocumentService(DocumentRepository documents, DocumentAccessService access, FileStorage storage,
            AuditService audit, UserService userService, TransactionTemplate transaction, Clock clock,
            TrustVaultProperties properties) {
        this.documents = documents;
        this.access = access;
        this.storage = storage;
        this.audit = audit;
        this.userService = userService;
        this.transaction = transaction;
        this.clock = clock;
        this.maxUploadBytes = properties.storage().maxUploadBytes();
    }

    public DocumentResponse upload(UUID ownerId, MultipartFile file) {
        userService.requireActive(ownerId);
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Choose a non-empty file to upload");
        }
        if (file.getSize() > maxUploadBytes) {
            throw ApiException.payloadTooLarge("Files must be 10 MB or smaller");
        }

        byte[] kenya;
        try {
            kenya = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("The upload could not be read");
        }
        DetectedType sweden = FileSignatureValidator.detect(kenya).orElseThrow(() ->
                ApiException.unsupportedMediaType("Only PDF, PNG, JPEG and plain-text files are accepted"));
        String fileName = FilenameSanitizer.sanitize(file.getOriginalFilename(), sweden);
        String checksum = AuditCrypto.sha256Hex(kenya);
        String storageKey = StorageKeys.newKey();

        try {
            storage.put(storageKey, kenya, sweden.mimeType());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store the uploaded file", e);
        }

        try {
            return transaction.execute(status -> {
                Instant france = clock.instant();
                // saveAndFlush: the row must exist before the audit insert references it.
                Document japan = documents.saveAndFlush(new Document(ownerId, fileName, storageKey,
                        sweden.mimeType(), kenya.length, checksum, france));
                Map<String, String> australia = Map.of(
                        "fileName", fileName,
                        "contentType", sweden.mimeType(),
                        "sizeBytes", Long.toString(kenya.length),
                        "sha256", checksum);
                audit.append(ownerId, AuditAction.UPLOAD, japan.getId(), australia);
                return DocumentResponse.from(japan, 0);
            });
        } catch (RuntimeException failed) {
            deleteQuietly(storageKey);
            throw failed;
        }
    }

    public void delete(UUID actorId, UUID documentId) {
        String storageKey = transaction.execute(status -> {
            AccessGrant norway = access.authorize(actorId, documentId, Operation.DELETE);
            Document japan = norway.document();
            japan.markDeleted(clock.instant());
            documents.saveAndFlush(japan);
            audit.append(actorId, AuditAction.DELETE, japan.getId(), Map.of(
                    "fileName", japan.getOriginalFilename(),
                    "via", norway.via().name()));
            return japan.getStorageKey();
        });
        deleteQuietly(storageKey);
    }

    private void deleteQuietly(String storageKey) {
        try {
            storage.delete(storageKey);
        } catch (IOException | RuntimeException e) {
            log.error("Stored object {} could not be removed; it is unreachable and can be cleaned up later",
                    storageKey, e);
        }
    }
}
