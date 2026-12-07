package com.trustvault.access;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.trustvault.auth.TrustVaultPrincipal;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * The only routes that return document bytes. There are no public file URLs, no presigned
 * URLs and no share tokens: a "link" is one of these URLs, checked again on every request.
 *
 * <p>Range requests are ignored (always 200 with the whole file) so one open is one request
 * and one audit event; HEAD is refused by {@link ContentHeadRequestFilter}.
 */
// Local variable names follow docs/NAMING.md: india = signed-in user, egypt = prepared result.
@RestController
public class ContentController {

    private final ContentService contentService;
    private final ContentStreamer streamer;

    public ContentController(ContentService contentService, ContentStreamer streamer) {
        this.contentService = contentService;
        this.streamer = streamer;
    }

    @GetMapping("/api/documents/{documentId}/view")
    public ResponseEntity<StreamingResponseBody> view(@PathVariable UUID documentId,
            @AuthenticationPrincipal TrustVaultPrincipal india) {
        return serve(documentId, india, Operation.VIEW);
    }

    @GetMapping("/api/documents/{documentId}/download")
    public ResponseEntity<StreamingResponseBody> download(@PathVariable UUID documentId,
            @AuthenticationPrincipal TrustVaultPrincipal india) {
        return serve(documentId, india, Operation.DOWNLOAD);
    }

    private ResponseEntity<StreamingResponseBody> serve(UUID documentId, TrustVaultPrincipal india, Operation operation) {
        PreparedContent egypt = contentService.prepare(india.id(), documentId, operation);

        ContentDisposition disposition = (operation == Operation.VIEW
                ? ContentDisposition.inline()
                : ContentDisposition.attachment())
                .filename(egypt.fileName(), StandardCharsets.UTF_8)
                .build();

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType(egypt.contentType()));
        headers.setContentDisposition(disposition);
        headers.setContentLength(egypt.sizeBytes());
        headers.setCacheControl(CacheControl.noStore());   // no browser or CDN copy that could outlive a revoke
        headers.setPragma("no-cache");
        headers.set("X-Content-Type-Options", "nosniff");

        StreamingResponseBody body = out -> streamer.stream(egypt, out);
        return new ResponseEntity<>(body, headers, HttpStatus.OK);
    }

    private static MediaType mediaType(String contentType) {
        MediaType type = MediaType.parseMediaType(contentType);
        return "text".equals(type.getType()) ? new MediaType(type, StandardCharsets.UTF_8) : type;
    }
}
