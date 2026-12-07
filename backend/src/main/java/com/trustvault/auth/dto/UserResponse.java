package com.trustvault.auth.dto;

import java.util.UUID;

import com.trustvault.user.User;

/** Public view of an account. Never includes the password hash or status internals. */
public record UserResponse(UUID id, String name, String email, String role) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole().name());
    }
}
