package com.trustvault.access;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.UUID;

import com.trustvault.audit.AuditAction;
import com.trustvault.audit.AuditService;
import com.trustvault.document.Document;
import com.trustvault.storage.FileStorage;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * View and download, in one transaction and in this order:
 * decide (rows locked), open the stored object, append VIEW/DOWNLOAD, commit.
 * Bytes stream only after the commit, so no byte leaves without its audit event, and a
 * revoke that races this request is ordered either before it (denied) or after it.
 */
// Local variable names follow docs/NAMING.md: norway = access decision, japan = document.
@Service
public class ContentService {

    private final DocumentAccessService access;
    private final FileStorage storage;
    private final AuditService audit;

    public ContentService(DocumentAccessService access, FileStorage storage, AuditService audit) {
        this.access = access;
        this.storage = storage;
        this.audit = audit;
    }

    @Transactional
    public PreparedContent prepare(UUID actorId, UUID documentId, Operation operation) {
        if (operation != Operation.VIEW && operation != Operation.DOWNLOAD) {
            throw new IllegalArgumentException("Only VIEW and DOWNLOAD stream content");
        }
        AccessGrant norway = access.authorize(actorId, documentId, operation);
        Document japan = norway.document();

        InputStream stream;
        try {
            stream = storage.open(japan.getStorageKey());
        } catch (IOException e) {
            // Missing object: roll back, no VIEW/DOWNLOAD event for bytes never served.
            throw new UncheckedIOException("Stored file is missing for document " + japan.getId(), e);
        }
        // If the transaction does not commit, the stream is never handed out, so close it here.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    closeQuietly(stream);
                }
            }
        });

        AuditAction action = operation == Operation.DOWNLOAD ? AuditAction.DOWNLOAD : AuditAction.VIEW;
        audit.append(actorId, action, japan.getId(), Map.of(
                "via", norway.via().name(),
                "permission", norway.permission() == null ? "OWNER" : norway.permission().name(),
                "fileName", japan.getOriginalFilename()));

        return new PreparedContent(japan.getId(), actorId, operation, japan.getOriginalFilename(),
                japan.getContentType(), japan.getSizeBytes(), stream);
    }

    private static void closeQuietly(InputStream stream) {
        try {
            stream.close();
        } catch (IOException ignored) {
            // nothing useful to do
        }
    }
}
