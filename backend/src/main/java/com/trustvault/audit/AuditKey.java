package com.trustvault.audit;

import java.util.Base64;

import com.trustvault.config.TrustVaultProperties;

import org.springframework.stereotype.Component;

/**
 * The HMAC key that seals audit events and checkpoints. It lives outside the database
 * (environment variable), so someone with database access alone cannot forge a valid chain.
 * The application refuses to start without a key of at least 32 bytes.
 */
@Component
public class AuditKey {

    private final byte[] key;

    public AuditKey(TrustVaultProperties properties) {
        String encoded = properties.audit().hmacKey();
        if (encoded == null || encoded.isBlank()) {
            throw new IllegalStateException("AUDIT_HMAC_KEY (trustvault.audit.hmac-key) must be set to a base64 "
                    + "value of at least 32 random bytes, e.g. `openssl rand -base64 32`");
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(encoded.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("AUDIT_HMAC_KEY is not valid base64", e);
        }
        if (decoded.length < 32) {
            throw new IllegalStateException("AUDIT_HMAC_KEY must decode to at least 32 bytes");
        }
        this.key = decoded;
    }

    public String mac(String data) {
        return AuditCrypto.hmacSha256Hex(key, data);
    }
}
