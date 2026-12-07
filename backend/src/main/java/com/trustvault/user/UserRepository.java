package com.trustvault.user;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

    /** Emails are stored normalised (lower-case), so pass {@code Emails.normalize(...)}. */
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
