package com.talkcs.backend.service;

import com.talkcs.backend.model.EmailVerificationToken;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.EmailVerificationTokenRepository;
import com.talkcs.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDateTime;
import java.util.UUID;

/** Confirms that a newly registered user owns their email address. */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    static final int VALID_HOURS = 24;

    private final EmailVerificationTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.base-url}")
    private String baseUrl;

    /** Development aid: also write the confirmation link to the log. Off unless MAIL_LOG_LINKS=true. */
    @Value("${app.mail.log-links:false}")
    private boolean logLinks;

    /** Replaces any earlier token of the user and emails a new confirmation link. */
    @Transactional
    public void sendVerification(User user) {
        tokenRepository.deleteByUser(user);
        String token = UUID.randomUUID().toString();
        tokenRepository.save(EmailVerificationToken.builder()
                .token(token)
                .user(user)
                .expiresAt(LocalDateTime.now().plusHours(VALID_HOURS))
                .build());

        String link = baseUrl + "/verify-email?token=" + token;
        if (logLinks) {
            log.info("Email verification link for {}: {}", user.getEmail(), link);
        }
        String safeLink = HtmlUtils.htmlEscape(link);
        String body = "<div style='font-family:sans-serif;max-width:600px'>"
                + "<h2 style='color:#ea580c'>TalkCS</h2>"
                + "<p>Welcome to TalkCS! Click the link below to confirm your email address. "
                + "It expires in " + VALID_HOURS + " hours.</p>"
                + "<p><a href='" + safeLink + "' style='color:#ea580c'>" + safeLink + "</a></p>"
                + "<p>Confirming asks for the password you chose when registering.</p>"
                + "<p>If you did not create a TalkCS account, ignore this email: the account cannot be "
                + "used without confirmation. To use this address yourself, choose \"Forgot password\" "
                + "on the sign-in page.</p>"
                + "</div>";
        emailService.sendTransactionalEmail(user, "Confirm your TalkCS email", body);
    }

    /** Sends a new link if the address belongs to an unverified account; silent otherwise. */
    @Transactional
    public void resendVerification(String email) {
        if (email == null || email.isBlank()) return;
        userRepository.findByEmailNormalized(email)
                .filter(user -> !user.isEmailVerified())
                .ifPresent(this::sendVerification);
    }

    /**
     * Marks the account as verified. The link proves ownership of the mailbox; the password
     * proves that the same person chose the account's credentials, so someone who registered
     * another person's address cannot have it confirmed by an unsuspecting click. The token
     * can be used only once.
     */
    @Transactional
    public void verify(String token, String password) {
        EmailVerificationToken verification = tokenRepository.findByToken(token == null ? "" : token)
                .orElseThrow(() -> new RuntimeException("Invalid or expired verification link"));
        if (verification.getExpiresAt().isBefore(LocalDateTime.now())) {
            tokenRepository.delete(verification);
            throw new RuntimeException("Invalid or expired verification link");
        }
        User user = verification.getUser();
        if (password == null || !passwordEncoder.matches(password, user.getPassword())) {
            // The token stays valid, so the owner can retry with the right password
            throw new RuntimeException("Incorrect password");
        }
        user.setEmailVerified(true);
        userRepository.save(user);
        tokenRepository.delete(verification);
    }
}
