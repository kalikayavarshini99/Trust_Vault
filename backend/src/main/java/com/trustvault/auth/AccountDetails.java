package com.trustvault.auth;

import java.io.Serial;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

/** Spring Security's view of an account during the password check only. */
public class AccountDetails extends User {

    @Serial
    private static final long serialVersionUID = 1L;

    private final UUID id;
    private final String role;

    public AccountDetails(UUID id, String email, String passwordHash, String role, boolean enabled) {
        super(email, passwordHash, enabled, true, true, true, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        this.id = id;
        this.role = role;
    }

    public UUID getId() {
        return id;
    }

    public String getRole() {
        return role;
    }
}
