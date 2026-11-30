package com.talkcs.backend.service;

import com.talkcs.backend.model.PendingRegistration;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.PendingRegistrationRepository;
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
import java.util.List;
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

    @Mock private PendingRegistrationRepository pendingRepository;
    @Mock private UserRepository userRepository;
    @Mock private EmailService emailService;
    @Mock private PasswordEncoder passwordEncoder;
    @InjectMocks private EmailVerificationService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "baseUrl", "http://localhost:5173");
    }

    private PendingRegistration pending(String token, LocalDateTime expiresAt) {
        return PendingRegistration.builder().id(1L).token(token).username("newuser").email("new@test.com")
            .passwordHash("ENC").createdAt(LocalDateTime.now()).expiresAt(expiresAt).build();
    }

    @Test
    void startRegistration_storesPendingAndEmailsLink() {
        when(pendingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.startRegistration("newuser", "new@test.com", "ENC");

        ArgumentCaptor<PendingRegistration> saved = ArgumentCaptor.forClass(PendingRegistration.class);
        verify(pendingRepository, atLeastOnce()).save(saved.capture());
        PendingRegistration p = saved.getValue();
        assertThat(p.getLastSentAt()).isNotNull();
        assertThat(p.getUsername()).isEqualTo("newuser");
        assertThat(p.getPasswordHash()).isEqualTo("ENC");
        assertThat(p.getExpiresAt()).isAfter(LocalDateTime.now().plusHours(23));
        verify(emailService).sendTransactionalEmailTo(eq("new@test.com"), anyString(),
            contains("http://localhost:5173/verify-email?token=" + p.getToken()));
        // no account yet
        verifyNoInteractions(userRepository);
    }

    @Test
    void verify_createsTheAccountAndClearsOtherAttempts() {
        when(pendingRepository.findByToken("abc")).thenReturn(Optional.of(pending("abc", LocalDateTime.now().plusHours(1))));
        when(passwordEncoder.matches("Password1!", "ENC")).thenReturn(true);

        service.verify("abc", "Password1!");

        ArgumentCaptor<User> user = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(user.capture());
        assertThat(user.getValue().getUsername()).isEqualTo("newuser");
        assertThat(user.getValue().getEmail()).isEqualTo("new@test.com");
        assertThat(user.getValue().getPassword()).isEqualTo("ENC");
        assertThat(user.getValue().getRole()).isEqualTo("STUDENT");
        verify(pendingRepository).deleteByEmail("new@test.com");
        verify(pendingRepository).deleteByUsername("newuser");
    }

    @Test
    void verify_requiresThePasswordChosenAtRegistration() {
        // e.g. someone registered another person's address, and that person clicks the link
        when(pendingRepository.findByToken("abc")).thenReturn(Optional.of(pending("abc", LocalDateTime.now().plusHours(1))));
        when(passwordEncoder.matches("guess", "ENC")).thenReturn(false);

        assertThatThrownBy(() -> service.verify("abc", "guess")).hasMessage("Incorrect password");
        assertThatThrownBy(() -> service.verify("abc", null)).hasMessage("Incorrect password");
        verify(userRepository, never()).saveAndFlush(any());
        // the link stays usable for the real owner
        verify(pendingRepository, never()).delete(any());
    }

    @Test
    void verify_rejectsUnknownOrUsedToken() {
        when(pendingRepository.findByToken(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verify("used", "Password1!")).hasMessage("Invalid or expired verification link");
        verifyNoInteractions(userRepository);
    }

    @Test
    void verify_rejectsExpiredToken() {
        PendingRegistration old = pending("old", LocalDateTime.now().minusMinutes(1));
        when(pendingRepository.findByToken("old")).thenReturn(Optional.of(old));

        assertThatThrownBy(() -> service.verify("old", "Password1!")).hasMessage("Invalid or expired verification link");
        verify(pendingRepository).delete(old);
        verifyNoInteractions(userRepository);
    }

    @Test
    void verify_failsWhenTheUsernameWasTakenMeanwhile() {
        PendingRegistration p = pending("abc", LocalDateTime.now().plusHours(1));
        when(pendingRepository.findByToken("abc")).thenReturn(Optional.of(p));
        when(passwordEncoder.matches("Password1!", "ENC")).thenReturn(true);
        when(userRepository.existsByUsername("newuser")).thenReturn(true);

        assertThatThrownBy(() -> service.verify("abc", "Password1!")).hasMessageContaining("Username already exists");
        verify(userRepository, never()).saveAndFlush(any());
        verify(pendingRepository).delete(p);
    }

    @Test
    void verify_failsWhenTheEmailWasRegisteredMeanwhile() {
        PendingRegistration p = pending("abc", LocalDateTime.now().plusHours(1));
        when(pendingRepository.findByToken("abc")).thenReturn(Optional.of(p));
        when(passwordEncoder.matches("Password1!", "ENC")).thenReturn(true);
        when(userRepository.existsByEmailIgnoreCase("new@test.com")).thenReturn(true);

        assertThatThrownBy(() -> service.verify("abc", "Password1!")).hasMessage("Email already exists");
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void resend_givesTheLatestPendingRegistrationANewLink() {
        PendingRegistration p = pending("first", LocalDateTime.now().plusHours(1));
        when(pendingRepository.findFirstByEmailOrderByCreatedAtDesc("new@test.com")).thenReturn(Optional.of(p));
        when(pendingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.resendVerification(" New@Test.com ");

        assertThat(p.getToken()).isNotEqualTo("first");
        verify(emailService).sendTransactionalEmailTo(eq("new@test.com"), anyString(), contains(p.getToken()));
    }

    @Test
    void resend_isSilentWithoutPendingRegistration() {
        when(pendingRepository.findFirstByEmailOrderByCreatedAtDesc("nobody@test.com")).thenReturn(Optional.empty());

        service.resendVerification("nobody@test.com");
        service.resendVerification("  ");

        verifyNoInteractions(emailService);
    }

    @Test
    void isPending_matchesOnlyUnexpiredRegistrationWithThePassword() {
        PendingRegistration live = pending("a", LocalDateTime.now().plusHours(1));
        when(pendingRepository.findByEmailOrderByCreatedAtDesc("new@test.com")).thenReturn(List.of(live));
        when(passwordEncoder.matches("Password1!", "ENC")).thenReturn(true);
        when(passwordEncoder.matches("wrong", "ENC")).thenReturn(false);

        assertThat(service.isPending("New@test.com", "Password1!")).isTrue();
        assertThat(service.isPending("new@test.com", "wrong")).isFalse();
    }

    @Test
    void removeExpired_deletesOldPendingRegistrations() {
        service.removeExpired();
        verify(pendingRepository).deleteByExpiresAtBefore(any(LocalDateTime.class));
    }

    @Test
    void startRegistration_refusesAnotherEmailWithinAMinute() {
        PendingRegistration recent = pending("a", LocalDateTime.now().plusHours(1));
        recent.setLastSentAt(LocalDateTime.now().minusSeconds(10));
        when(pendingRepository.findByEmailOrderByCreatedAtDesc("new@test.com")).thenReturn(List.of(recent));

        assertThatThrownBy(() -> service.startRegistration("other", "new@test.com", "ENC"))
            .hasMessageContaining("Please wait a minute");
        verifyNoInteractions(emailService);
    }

    @Test
    void startRegistration_keepsOnlyTheNewestAttemptsPerEmail() {
        LocalDateTime old = LocalDateTime.now().minusMinutes(10);
        PendingRegistration p1 = pending("p1", old.plusHours(24)), p2 = pending("p2", old.plusHours(24)), p3 = pending("p3", old.plusHours(24));
        for (PendingRegistration p : List.of(p1, p2, p3)) p.setLastSentAt(old);
        when(pendingRepository.findByEmailOrderByCreatedAtDesc("new@test.com")).thenReturn(List.of(p1, p2, p3));
        when(pendingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.startRegistration("newuser", "new@test.com", "ENC");

        // newest-first list: the oldest attempt (p3) makes room for the new one
        verify(pendingRepository).deleteAll(List.of(p3));
    }

    @Test
    void resend_isSilentWithinAMinuteOfTheLastEmail() {
        PendingRegistration recent = pending("first", LocalDateTime.now().plusHours(1));
        recent.setLastSentAt(LocalDateTime.now().minusSeconds(5));
        when(pendingRepository.findFirstByEmailOrderByCreatedAtDesc("new@test.com")).thenReturn(Optional.of(recent));

        service.resendVerification("new@test.com");

        assertThat(recent.getToken()).isEqualTo("first");
        verifyNoInteractions(emailService);
    }
}
