package com.trustvault.config;

import java.io.IOException;
import java.nio.file.Path;

import com.trustvault.audit.AnchorStore;
import com.trustvault.audit.LocalAnchorStore;
import com.trustvault.audit.S3AnchorStore;
import com.trustvault.storage.FileStorage;
import com.trustvault.storage.LocalFileStorage;
import com.trustvault.storage.S3FileStorage;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/** Chooses local folders (development) or private S3 buckets (production) from configuration. */
@Configuration(proxyBeanMethods = false)
public class StorageConfig {

    @Bean
    FileStorage fileStorage(TrustVaultProperties properties, ObjectProvider<S3Client> s3) throws IOException {
        TrustVaultProperties.Storage storage = properties.storage();
        return switch (storage.type()) {
            case "s3" -> new S3FileStorage(s3.getObject(), required(storage.s3Bucket(), "S3_BUCKET"));
            case "local" -> new LocalFileStorage(Path.of(storage.localDir()));
            default -> throw new IllegalStateException("trustvault.storage.type must be 'local' or 's3'");
        };
    }

    @Bean
    AnchorStore anchorStore(TrustVaultProperties properties, ObjectProvider<S3Client> s3) throws IOException {
        TrustVaultProperties.Audit audit = properties.audit();
        return switch (audit.anchorType()) {
            case "s3" -> new S3AnchorStore(s3.getObject(), required(audit.anchorS3Bucket(), "ANCHOR_S3_BUCKET"));
            case "local" -> new LocalAnchorStore(Path.of(audit.anchorLocalDir()));
            default -> throw new IllegalStateException("trustvault.audit.anchor-type must be 'local' or 's3'");
        };
    }

    /** Created only when an S3-backed store asks for it. Uses the default credential chain (instance role). */
    @Bean(destroyMethod = "close")
    @Lazy
    S3Client s3Client(TrustVaultProperties properties) {
        return S3Client.builder().region(Region.of(properties.storage().s3Region())).build();
    }

    private static String required(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be set when S3 storage is selected");
        }
        return value;
    }
}
