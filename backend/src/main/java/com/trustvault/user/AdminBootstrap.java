package com.trustvault.user;

import java.time.Clock;

import com.trustvault.common.Emails;
import com.trustvault.config.TrustVaultProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the administrator from ADMIN_EMAIL / ADMIN_PASSWORD on startup, once.
 *
 * <p>Nobody can register as admin. If an ordinary account already holds the configured
 * email, it is deliberately NOT promoted: someone could have registered that address
 * first in order to be made admin.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final TrustVaultProperties properties;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public AdminBootstrap(TrustVaultProperties properties, UserRepository users, PasswordEncoder passwordEncoder,
            Clock clock) {
        this.properties = properties;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        TrustVaultProperties.Admin admin = properties.admin();
        if (admin.email() == null || admin.email().isBlank() || admin.password() == null || admin.password().isBlank()) {
            log.info("No bootstrap admin configured (ADMIN_EMAIL / ADMIN_PASSWORD not set)");
            return;
        }
        String email = Emails.normalize(admin.email());
        users.findByEmail(email).ifPresentOrElse(existing -> {
            if (!existing.isAdmin()) {
                log.warn("ADMIN_EMAIL {} belongs to an ordinary account; it was not promoted", email);
            }
        }, () -> {
            PasswordPolicy.check(admin.password());
            users.save(new User(admin.name(), email, passwordEncoder.encode(admin.password()), UserRole.ADMIN,
                    clock.instant()));
            log.info("Bootstrap admin {} created", email);
        });
    }
}
