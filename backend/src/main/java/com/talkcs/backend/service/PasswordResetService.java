package com.talkcs.backend.service;

import com.talkcs.backend.model.PasswordResetToken;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.PasswordResetTokenRepository;
import com.talkcs.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.base-url}")
    private String baseUrl;

    @Transactional
    public void requestReset(String email) {
        // Silently do nothing if email not found (don't reveal user existence)
        var userOpt = userRepository.findByEmailNormalized(email);
        if (userOpt.isEmpty()) {
            return;
        }

        User user = userOpt.get();

        // Delete any existing tokens for this user
        passwordResetTokenRepository.deleteByUser(user);

        // Generate UUID token
        String token = UUID.randomUUID().toString();

        // Create and save reset token (expires in 1 hour)
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .token(token)
                .user(user)
                .expiresAt(LocalDateTime.now().plusHours(1))
                .used(false)
                .build();
        passwordResetTokenRepository.save(resetToken);

        // Send email
        String resetLink = baseUrl + "/reset-password?token=" + token;
        String safeLink = HtmlUtils.htmlEscape(resetLink);
        String emailBody = "<div style='font-family:sans-serif;max-width:600px'>"
                + "<h2 style='color:#ea580c'>TalkCS</h2>"
                + "<p>Click the link below to reset your TalkCS password. It expires in 1 hour.</p>"
                + "<p><a href='" + safeLink + "' style='color:#ea580c'>" + safeLink + "</a></p>"
                + "<p>If you did not request this, you can ignore this email.</p>"
                + "</div>";
        try {
            // Transactional email: sent even if the user turned notification emails off
            emailService.sendTransactionalEmail(
                    user,
                    "Reset your TalkCS password",
                    emailBody
            );
        } catch (Exception e) {
            log.warn("Failed to send reset email to {}: {}", email, e.getMessage());
        }
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        var tokenOpt = passwordResetTokenRepository.findByToken(token);

        if (tokenOpt.isEmpty()) {
            throw new RuntimeException("Invalid or expired token");
        }

        PasswordResetToken resetToken = tokenOpt.get();

        // Check if token is already used
        if (resetToken.isUsed()) {
            throw new RuntimeException("Invalid or expired token");
        }

        // Check if token has expired
        if (resetToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new RuntimeException("Invalid or expired token");
        }

        // Update user password
        User user = resetToken.getUser();
        user.setPassword(passwordEncoder.encode(newPassword));
        // Signs out every session: tokens issued before this moment are refused from now on
        user.setPasswordChangedAt(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        userRepository.save(user);

        // Mark token as used
        resetToken.setUsed(true);
        passwordResetTokenRepository.save(resetToken);

        log.info("Password reset successfully for user: {}", user.getUsername());
    }
}
