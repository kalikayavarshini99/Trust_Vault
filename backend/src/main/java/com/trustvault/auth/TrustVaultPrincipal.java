package com.trustvault.auth;

import java.io.Serial;
import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/**
 * What the session remembers about the signed-in user: an ID, an email and the role at login.
 * No password hash and no document permissions are ever stored in the session; permissions
 * are read from the database on each request, which is what makes revocation immediate.
 */
public record TrustVaultPrincipal(UUID id, String email, String role) implements Principal, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    public String getName() {
        return email;
    }
}
