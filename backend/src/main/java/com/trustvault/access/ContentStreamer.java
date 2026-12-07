package com.trustvault.access;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import com.trustvault.config.TrustVaultProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Copies an authorised file to the response, re-checking access every {@code recheckBytes}
 * (1 MiB by default). If the owner revokes access mid-transfer, the transfer is aborted:
 * the client receives fewer bytes than Content-Length announced and treats it as failed.
 */
@Component
public class ContentStreamer {

    private static final Logger log = LoggerFactory.getLogger(ContentStreamer.class);

    private final DocumentAccessService access;
    private final int recheckBytes;

    public ContentStreamer(DocumentAccessService access, TrustVaultProperties properties) {
        this.access = access;
        this.recheckBytes = Math.max(8192, properties.content().recheckBytes());
    }

    public void stream(PreparedContent content, OutputStream out) throws IOException {
        try (InputStream in = content.stream()) {
            byte[] buffer = new byte[8192];
            long sinceCheck = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                sinceCheck += read;
                if (sinceCheck >= recheckBytes) {
                    sinceCheck = 0;
                    out.flush();
                    if (!access.isStillAuthorized(content.actorId(), content.documentId(), content.operation())) {
                        log.warn("ACCESS_DENIED action=STREAM_ABORTED actor={} document={} reason=ACCESS_ENDED_MID_TRANSFER",
                                content.actorId(), content.documentId());
                        throw new IOException("Access ended during transfer");
                    }
                }
            }
            out.flush();
        }
    }
}
