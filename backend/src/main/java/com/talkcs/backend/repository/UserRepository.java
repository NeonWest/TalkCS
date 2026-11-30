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
    boolean existsByUsername(String username);
    Optional<User> findByUsername(String username);
    List<User> findByUsernameContainingIgnoreCase(String username);
    List<User> findTop20ByOrderByReputationDesc();
    long countByCreatedAtAfter(LocalDateTime date);
    Page<User> findByUsernameContainingIgnoreCase(String username, Pageable pageable);
    List<User> findByUsernameContainingIgnoreCaseAndUsernameNot(String username, String currentUsername, Pageable pageable);

    // Single UPDATE statement so concurrent reputation changes are not lost.
    // Native: in JPQL Hibernate casts :delta to the column definition ("integer default 0").
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE users SET reputation = reputation + :delta WHERE id = :userId", nativeQuery = true)
    int adjustReputation(@Param("userId") Long userId, @Param("delta") int delta);
}
