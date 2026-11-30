package com.talkcs.backend.service;

import com.talkcs.backend.model.EmailVerificationToken;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.EmailVerificationTokenRepository;
import com.talkcs.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTests {

    @Mock private EmailVerificationTokenRepository tokenRepository;
    @Mock private UserRepository userRepository;
    @Mock private EmailService emailService;
    @Mock private PasswordEncoder passwordEncoder;
    @InjectMocks private EmailVerificationService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "baseUrl", "http://localhost:5173");
    }

    private User unverified() {
        return User.builder().id(1L).email("new@test.com").username("new").password("ENC").build();
    }

    @Test
    void newUsersStartUnverified() {
        assertThat(unverified().isEmailVerified()).isFalse();
    }

    @Test
    void sendVerification_replacesOldTokenAndEmailsLink() {
        User user = unverified();

        service.sendVerification(user);

        verify(tokenRepository).deleteByUser(user);
        ArgumentCaptor<EmailVerificationToken> saved = ArgumentCaptor.forClass(EmailVerificationToken.class);
        verify(tokenRepository).save(saved.capture());
        EmailVerificationToken token = saved.getValue();
        assertThat(token.getUser()).isSameAs(user);
        assertThat(token.getExpiresAt()).isAfter(LocalDateTime.now().plusHours(23));
        // transactional: sent even when notification emails are turned off
        verify(emailService).sendTransactionalEmail(eq(user), anyString(),
            contains("http://localhost:5173/verify-email?token=" + token.getToken()));
    }

    @Test
    void verify_marksUserVerifiedAndConsumesToken() {
        User user = unverified();
        EmailVerificationToken token = EmailVerificationToken.builder()
            .token("abc").user(user).expiresAt(LocalDateTime.now().plusHours(1)).build();
        when(tokenRepository.findByToken("abc")).thenReturn(Optional.of(token));
        when(passwordEncoder.matches("Password1!", "ENC")).thenReturn(true);

        service.verify("abc", "Password1!");

        assertThat(user.isEmailVerified()).isTrue();
        verify(userRepository).save(user);
        verify(tokenRepository).delete(token);
    }

    @Test
    void verify_requiresTheAccountPassword() {
        // e.g. someone registered another person's address, and that person clicks the link
        User user = unverified();
        EmailVerificationToken token = EmailVerificationToken.builder()
            .token("abc").user(user).expiresAt(LocalDateTime.now().plusHours(1)).build();
        when(tokenRepository.findByToken("abc")).thenReturn(Optional.of(token));
        when(passwordEncoder.matches("guess", "ENC")).thenReturn(false);

        assertThatThrownBy(() -> service.verify("abc", "guess")).hasMessage("Incorrect password");
        assertThatThrownBy(() -> service.verify("abc", null)).hasMessage("Incorrect password");
        assertThat(user.isEmailVerified()).isFalse();
        // the link stays usable for the real owner
        verify(tokenRepository, never()).delete(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void verify_rejectsUnknownOrUsedToken() {
        when(tokenRepository.findByToken(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verify("used", "Password1!"))
            .hasMessage("Invalid or expired verification link");
        verify(userRepository, never()).save(any());
    }

    @Test
    void verify_rejectsExpiredToken() {
        User user = unverified();
        EmailVerificationToken token = EmailVerificationToken.builder()
            .token("old").user(user).expiresAt(LocalDateTime.now().minusMinutes(1)).build();
        when(tokenRepository.findByToken("old")).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.verify("old", "Password1!"))
            .hasMessage("Invalid or expired verification link");
        assertThat(user.isEmailVerified()).isFalse();
        verify(tokenRepository).delete(token);
    }

    @Test
    void resend_sendsNewLinkOnlyToUnverifiedAccounts() {
        User user = unverified();
        when(userRepository.findByEmailNormalized("new@test.com")).thenReturn(Optional.of(user));

        service.resendVerification("new@test.com");

        verify(emailService).sendTransactionalEmail(eq(user), anyString(), anyString());
    }

    @Test
    void resend_isSilentForVerifiedOrUnknownAccounts() {
        User verified = User.builder().email("old@test.com").emailVerified(true).build();
        when(userRepository.findByEmailNormalized("old@test.com")).thenReturn(Optional.of(verified));
        when(userRepository.findByEmailNormalized("nobody@test.com")).thenReturn(Optional.empty());

        service.resendVerification("old@test.com");
        service.resendVerification("nobody@test.com");
        service.resendVerification("  ");

        verifyNoInteractions(emailService);
        verify(tokenRepository, never()).save(any());
    }
}
