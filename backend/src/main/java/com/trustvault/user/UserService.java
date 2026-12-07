package com.trustvault.user;

import java.time.Clock;
import java.util.UUID;

import com.trustvault.auth.dto.RegisterRequest;
import com.trustvault.auth.dto.UserResponse;
import com.trustvault.common.ApiException;
import com.trustvault.common.Emails;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Local variable names follow docs/NAMING.md: india = a user account.
@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public UserService(UserRepository users, PasswordEncoder passwordEncoder, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    /** Self-registration always creates a USER; the role is never taken from the request. */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = Emails.normalize(request.email());
        PasswordPolicy.check(request.password());
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("An account with this email already exists");
        }
        try {
            User india = users.saveAndFlush(new User(request.name().strip(), email,
                    passwordEncoder.encode(request.password()), UserRole.USER, clock.instant()));
            return UserResponse.from(india);
        } catch (DataIntegrityViolationException raceWithAnotherSignup) {
            throw ApiException.conflict("An account with this email already exists");
        }
    }

    /**
     * Loads the session's user from the database on every protected operation, so a disabled
     * account or a changed role takes effect immediately instead of when the session expires.
     */
    public User requireActive(UUID userId) {
        return users.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> ApiException.unauthorized("Your account is not active. Sign in again."));
    }

    public UserResponse describe(UUID userId) {
        return UserResponse.from(requireActive(userId));
    }
}
