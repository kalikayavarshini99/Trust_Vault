package com.trustvault.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * All TrustVault-specific settings, bound from the {@code trustvault.*} properties.
 * Secrets (HMAC key, admin password) arrive through environment variables, never Git.
 */
@ConfigurationProperties("trustvault")
public record TrustVaultProperties(
        @DefaultValue Storage storage,
        @DefaultValue Audit audit,
        @DefaultValue Security security,
        @DefaultValue Admin admin,
        @DefaultValue Content content) {

    /** Where document bytes live: {@code local} (a private folder) or {@code s3}. */
    public record Storage(
            @DefaultValue("local") String type,
            @DefaultValue("./data/documents") String localDir,
            String s3Bucket,
            @DefaultValue("ap-south-1") String s3Region,
            @DefaultValue("10485760") long maxUploadBytes) {
    }

    /** Audit chain settings. The HMAC key is base64 and must decode to at least 32 bytes. */
    public record Audit(
            String hmacKey,
            @DefaultValue("local") String anchorType,
            @DefaultValue("./data/audit-anchor") String anchorLocalDir,
            String anchorS3Bucket,
            @DefaultValue("true") boolean checkpointsEnabled) {
    }

    public record Security(
            @DefaultValue("false") boolean secureCookies,
            @DefaultValue("0") int trustedProxyHops,
            @DefaultValue("5") int maxLoginFailuresPerEmail,
            @DefaultValue("20") int maxLoginFailuresPerIp,
            @DefaultValue("15m") Duration loginFailureWindow) {
    }

    /** Optional bootstrap administrator, created once at startup if the email is free. */
    public record Admin(String email, String password, @DefaultValue("Administrator") String name) {
    }

    /** How often (in bytes) a running download re-checks that access is still granted. */
    public record Content(@DefaultValue("1048576") int recheckBytes) {
    }
}
