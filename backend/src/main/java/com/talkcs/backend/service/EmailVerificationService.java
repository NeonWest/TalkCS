package com.talkcs.backend.service;

import com.talkcs.backend.model.PendingRegistration;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.PendingRegistrationRepository;
import com.talkcs.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Registration with email confirmation. Registering stores a pending registration and emails a
 * link; the user account is created only when the link is confirmed with the chosen password.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    static final int VALID_HOURS = 24;
    /** Limits on one address, against flooding it with emails or piling up attempts. */
    static final int MAX_PENDING_PER_EMAIL = 3;
    static final int EMAIL_COOLDOWN_SECONDS = 60;
    static final String INVALID_LINK = "Invalid or expired verification link";

    private final PendingRegistrationRepository pendingRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.base-url}")
    private String baseUrl;

    /** Development aid: also write the confirmation link to the log. Off unless MAIL_LOG_LINKS=true. */
    @Value("${app.mail.log-links:false}")
    private boolean logLinks;

    /**
     * Stores a pending registration and emails its confirmation link. At most one email per
     * minute goes to an address, and only the newest few attempts per address are kept.
     */
    @Transactional
    public void startRegistration(String username, String email, String passwordHash) {
        LocalDateTime now = LocalDateTime.now();
        List<PendingRegistration> earlier = pendingRepository.findByEmailOrderByCreatedAtDesc(email);
        if (!earlier.isEmpty() && recentlySent(earlier.get(0), now)) {
            throw new RuntimeException("A confirmation email was just sent to this address. Please wait a minute.");
        }
        // Keep room for the new attempt: drop the oldest ones beyond the limit
        if (earlier.size() >= MAX_PENDING_PER_EMAIL) {
            pendingRepository.deleteAll(earlier.subList(MAX_PENDING_PER_EMAIL - 1, earlier.size()));
        }
        PendingRegistration pending = pendingRepository.save(PendingRegistration.builder()
                .token(UUID.randomUUID().toString())
                .username(username)
                .email(email)
                .passwordHash(passwordHash)
                .createdAt(now)
                .expiresAt(now.plusHours(VALID_HOURS))
                .build());
        sendLink(pending);
    }

    /**
     * Sends a new link for the latest pending registration of this address, which replaces its
     * earlier link. Silent when there is none, so the answer reveals nothing.
     */
    @Transactional
    public void resendVerification(String email) {
        if (email == null || email.isBlank()) return;
        pendingRepository.findFirstByEmailOrderByCreatedAtDesc(normalize(email))
                .filter(pending -> !recentlySent(pending, LocalDateTime.now()))
                .ifPresent(pending -> {
            pending.setToken(UUID.randomUUID().toString());
            pending.setExpiresAt(LocalDateTime.now().plusHours(VALID_HOURS));
            sendLink(pendingRepository.save(pending));
        });
    }

    /** True if the address has a pending registration with this password (used at login). */
    public boolean isPending(String email, String password) {
        if (email == null || password == null) return false;
        LocalDateTime now = LocalDateTime.now();
        // Bounded by MAX_PENDING_PER_EMAIL, so a login costs at most a few password checks
        return pendingRepository.findByEmailOrderByCreatedAtDesc(normalize(email)).stream()
                .limit(MAX_PENDING_PER_EMAIL)
                .anyMatch(p -> p.getExpiresAt().isAfter(now) && passwordEncoder.matches(password, p.getPasswordHash()));
    }

    /**
     * Completes the registration: creates the user account. The link proves ownership of the
     * mailbox; the password proves the same person chose the credentials, so a link opened by
     * someone who did not register cannot create an account. A wrong password keeps the link valid.
     */
    @Transactional
    public void verify(String token, String password) {
        PendingRegistration pending = pendingRepository.findByToken(token == null ? "" : token)
                .orElseThrow(() -> new RuntimeException(INVALID_LINK));
        if (pending.getExpiresAt().isBefore(LocalDateTime.now())) {
            pendingRepository.delete(pending);
            throw new RuntimeException(INVALID_LINK);
        }
        if (password == null || !passwordEncoder.matches(password, pending.getPasswordHash())) {
            throw new RuntimeException("Incorrect password");
        }
        // Someone may have completed a registration with the same email or name in the meantime
        if (userRepository.existsByEmailIgnoreCase(pending.getEmail())) {
            pendingRepository.delete(pending);
            throw new RuntimeException("Email already exists");
        }
        if (userRepository.existsByUsername(pending.getUsername())) {
            pendingRepository.delete(pending);
            throw new RuntimeException("Username already exists. Please register again with another username.");
        }
        try {
            userRepository.saveAndFlush(User.builder()
                    .username(pending.getUsername())
                    .email(pending.getEmail())
                    .password(pending.getPasswordHash())
                    .role("STUDENT")
                    .createdAt(LocalDateTime.now())
                    .build());
        } catch (DataIntegrityViolationException e) {
            throw new RuntimeException("Email or username already exists");
        }
        // Other attempts for the same address or name can no longer succeed
        pendingRepository.deleteByEmail(pending.getEmail());
        pendingRepository.deleteByUsername(pending.getUsername());
    }

    /** Removes expired pending registrations once an hour. */
    @Scheduled(cron = "0 0 * * * *")
    public void removeExpired() {
        long removed = pendingRepository.deleteByExpiresAtBefore(LocalDateTime.now());
        if (removed > 0) log.info("Removed {} expired pending registrations", removed);
    }

    private static boolean recentlySent(PendingRegistration pending, LocalDateTime now) {
        return pending.getLastSentAt() != null
                && pending.getLastSentAt().isAfter(now.minusSeconds(EMAIL_COOLDOWN_SECONDS));
    }

    private void sendLink(PendingRegistration pending) {
        pending.setLastSentAt(LocalDateTime.now());
        pendingRepository.save(pending);
        String link = baseUrl + "/verify-email?token=" + pending.getToken();
        if (logLinks) {
            log.info("Email verification link for {}: {}", pending.getEmail(), link);
        }
        String safeLink = HtmlUtils.htmlEscape(link);
        String body = "<div style='font-family:sans-serif;max-width:600px'>"
                + "<h2 style='color:#ea580c'>TalkCS</h2>"
                + "<p>Welcome to TalkCS! Click the link below to confirm your email address and "
                + "complete your registration. It expires in " + VALID_HOURS + " hours.</p>"
                + "<p><a href='" + safeLink + "' style='color:#ea580c'>" + safeLink + "</a></p>"
                + "<p>Confirming asks for the password you chose when registering.</p>"
                + "<p>If you did not register on TalkCS, ignore this email: no account is created "
                + "without confirmation.</p>"
                + "</div>";
        emailService.sendTransactionalEmailTo(pending.getEmail(), "Confirm your TalkCS email", body);
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
