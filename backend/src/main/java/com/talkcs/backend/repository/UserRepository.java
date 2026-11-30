package com.talkcs.backend.repository;

import com.talkcs.backend.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByEmailIgnoreCase(String email);
    Optional<User> findFirstByEmailIgnoreCase(String email);
    long countByRole(String role);
    boolean existsByUsername(String username);
    Optional<User> findByUsername(String username);
    List<User> findByUsernameContainingIgnoreCase(String username);
    List<User> findTop20ByOrderByReputationDesc();
    long countByCreatedAtAfter(LocalDateTime date);
    Page<User> findByUsernameContainingIgnoreCase(String username, Pageable pageable);
    List<User> findByUsernameContainingIgnoreCaseAndUsernameNot(String username, String currentUsername, Pageable pageable);

    /**
     * Looks up a user by a login/reset email: trims and lowercases the input, tries an exact match
     * first (new accounts are stored lowercase), then falls back to a case-insensitive match so
     * legacy mixed-case accounts can still sign in.
     */
    default Optional<User> findByEmailNormalized(String email) {
        if (email == null) return Optional.empty();
        String normalized = email.trim().toLowerCase(java.util.Locale.ROOT);
        return findByEmail(normalized).or(() -> findFirstByEmailIgnoreCase(normalized));
    }
}
