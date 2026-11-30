package com.talkcs.backend.repository;

import com.talkcs.backend.model.EmailVerificationToken;
import com.talkcs.backend.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, Long> {
    Optional<EmailVerificationToken> findByToken(String token);

    @Transactional
    void deleteByUser(User user);
}
