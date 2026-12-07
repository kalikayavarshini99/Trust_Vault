package com.trustvault.sharing;

import java.util.List;
import java.util.UUID;

import com.trustvault.auth.TrustVaultPrincipal;
import com.trustvault.sharing.dto.ShareRequest;
import com.trustvault.sharing.dto.ShareResponse;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// Local variable names follow docs/NAMING.md: india = signed-in user.
@RestController
@RequestMapping("/api/documents/{documentId}/shares")
public class SharingController {

    private final SharingService sharingService;

    public SharingController(SharingService sharingService) {
        this.sharingService = sharingService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ShareResponse share(@PathVariable UUID documentId, @Valid @RequestBody ShareRequest body,
            @AuthenticationPrincipal TrustVaultPrincipal india) {
        return sharingService.share(india.id(), documentId, body);
    }

    @GetMapping
    public List<ShareResponse> list(@PathVariable UUID documentId, @AuthenticationPrincipal TrustVaultPrincipal india) {
        return sharingService.list(india.id(), documentId);
    }

    @DeleteMapping("/{recipientId}")
    public ResponseEntity<Void> revoke(@PathVariable UUID documentId, @PathVariable UUID recipientId,
            @AuthenticationPrincipal TrustVaultPrincipal india) {
        sharingService.revoke(india.id(), documentId, recipientId);
        return ResponseEntity.noContent().build();
    }
}
