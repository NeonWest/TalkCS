package com.talkcs.backend.service;

import com.talkcs.backend.dto.AuthResponse;
import com.talkcs.backend.dto.LoginRequest;
import com.talkcs.backend.dto.RegisterRequest;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.UserRepository;
import com.talkcs.backend.security.JwtUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final EmailVerificationService emailVerificationService;

    /**
     * Creates an unverified account and emails a confirmation link. No token is returned:
     * the user can log in only after confirming the address. Returns the stored email.
     * Deliberately not @Transactional: the unique-constraint violation must surface from
     * saveAndFlush inside the try block below, not at commit time.
     */
    public String register(RegisterRequest request){
        String email = normalizeEmail(request.getEmail());
        User pending = userRepository.findByEmailNormalized(email).orElse(null);
        if (pending != null && pending.isEmailVerified()) {
            throw new RuntimeException("Email already exists");
        }
        User sameName = userRepository.findByUsername(request.getUsername()).orElse(null);
        if (sameName != null && (pending == null || !sameName.getId().equals(pending.getId()))) {
            throw new RuntimeException("Username already exists");
        }
        // An unconfirmed account proves nothing about who owns the address. Registering again
        // with the same email replaces it (name, password, earlier links), so a stranger cannot
        // reserve someone else's email with a password of their own choosing.
        User user = pending != null ? pending : User.builder().role("STUDENT").build();
        user.setUsername(request.getUsername());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setCreatedAt(LocalDateTime.now());
        user.setEmailVerified(false);
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Lost a race with a concurrent registration: the unique constraints caught it
            if (userRepository.existsByEmailIgnoreCase(email)) {
                throw new RuntimeException("Email already exists");
            }
            throw new RuntimeException("Username already exists");
        }
        try {
            emailVerificationService.sendVerification(user);
        } catch (Exception e) {
            // The account exists; the user can ask for a new link from the login page
            log.warn("Could not send the verification email to {}: {}", email, e.getMessage());
        }
        return email;
    }

    public AuthResponse login(LoginRequest request){
        User user = userRepository.findByEmailNormalized(request.getEmail())
            .orElseThrow(() -> new RuntimeException("Invalid credentials"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new RuntimeException("Invalid credentials");
        }
        // Checked after the password, so the answer reveals nothing about other people's accounts
        if (!user.isEmailVerified()) {
            throw new EmailNotVerifiedException();
        }

        // Subject is the stored email: the JWT filter looks users up by exact email
        String token = jwtUtils.generateToken(user.getEmail());
        return AuthResponse.builder()
            .id(user.getId())
            .token(token)
            .username(user.getUsername())
            .email(user.getEmail())
            .role(user.getRole())
            .build();
    }

    private static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
