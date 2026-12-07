package com.trustvault;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * TrustVault: secure document sharing where every access is decided on the server,
 * revocation takes effect on the next request, and every action leaves one
 * hash-chained audit event.
 */
@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class TrustVaultApplication {

    public static void main(String[] args) {
        SpringApplication.run(TrustVaultApplication.class, args);
    }
}
