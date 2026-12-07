package com.trustvault.document;

import java.util.List;
import java.util.UUID;

import com.trustvault.auth.TrustVaultPrincipal;
import com.trustvault.document.dto.DocumentDetailResponse;
import com.trustvault.document.dto.DocumentResponse;
import com.trustvault.document.dto.SharedByMeResponse;
import com.trustvault.document.dto.SharedDocumentResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Controllers parse input and call services; they make no access decisions. The acting user
 * always comes from the session ({@code @AuthenticationPrincipal}), never from the request.
 */
// Local variable names follow docs/NAMING.md: india = signed-in user.
@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService documentService;
    private final DocumentQueryService queries;

    public DocumentController(DocumentService documentService, DocumentQueryService queries) {
        this.documentService = documentService;
        this.queries = queries;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse upload(@RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal TrustVaultPrincipal india) {
        return documentService.upload(india.id(), file);
    }

    @GetMapping("/owned")
    public List<DocumentResponse> owned(@AuthenticationPrincipal TrustVaultPrincipal india) {
        return queries.owned(india.id());
    }

    @GetMapping("/shared")
    public List<SharedDocumentResponse> sharedWithMe(@AuthenticationPrincipal TrustVaultPrincipal india) {
        return queries.sharedWithMe(india.id());
    }

    @GetMapping("/shared-by-me")
    public List<SharedByMeResponse> sharedByMe(@AuthenticationPrincipal TrustVaultPrincipal india) {
        return queries.sharedByMe(india.id());
    }

    @GetMapping("/{documentId}")
    public DocumentDetailResponse detail(@PathVariable UUID documentId,
            @AuthenticationPrincipal TrustVaultPrincipal india) {
        return queries.detail(india.id(), documentId);
    }

    @DeleteMapping("/{documentId}")
    public ResponseEntity<Void> delete(@PathVariable UUID documentId,
            @AuthenticationPrincipal TrustVaultPrincipal india) {
        documentService.delete(india.id(), documentId);
        return ResponseEntity.noContent().build();
    }
}
