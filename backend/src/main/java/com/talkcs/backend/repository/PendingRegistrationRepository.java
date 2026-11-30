package com.talkcs.backend.repository;

import com.talkcs.backend.model.PendingRegistration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PendingRegistrationRepository extends JpaRepository<PendingRegistration, Long> {
    Optional<PendingRegistration> findByToken(String token);

    List<PendingRegistration> findByEmailOrderByCreatedAtDesc(String email);

    Optional<PendingRegistration> findFirstByEmailOrderByCreatedAtDesc(String email);

    @Transactional
    void deleteByEmail(String email);

    @Transactional
    void deleteByUsername(String username);

    @Transactional
    long deleteByExpiresAtBefore(LocalDateTime time);
}
