package com.talkcs.backend.repository;

import com.talkcs.backend.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
    // Single UPDATE statement so concurrent reputation changes are not lost.
    // Native: in JPQL Hibernate casts :delta to the column definition ("integer default 0").
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE users SET reputation = reputation + :delta WHERE id = :userId", nativeQuery = true)
    int adjustReputation(@Param("userId") Long userId, @Param("delta") int delta);

    /** The stored reputation; loaded User entities keep their old value after adjustReputation. */
    @Query("SELECT u.reputation FROM User u WHERE u.id = :userId")
    int findReputationById(@Param("userId") Long userId);
}
