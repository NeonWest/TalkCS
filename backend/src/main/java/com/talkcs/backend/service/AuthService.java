package com.talkcs.backend.service;

import com.talkcs.backend.dto.AuthResponse;
import com.talkcs.backend.dto.LoginRequest;
import com.talkcs.backend.dto.RegisterRequest;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.UserRepository;
import com.talkcs.backend.security.JwtUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;

    // Deliberately not @Transactional: the unique-constraint violation must surface from
    // saveAndFlush inside the try block below, not at commit time.
    public AuthResponse register(RegisterRequest request){
        String email = normalizeEmail(request.getEmail());
        if(userRepository.existsByEmailIgnoreCase(email)){
            throw new RuntimeException("Email already exists");
        }
        if(userRepository.existsByUsername(request.getUsername())){
            throw new RuntimeException("Username already exists");
        }
        // Generate the token before saving, so a token failure never leaves a half-registered user
        String token = jwtUtils.generateToken(email);
        User user = User.builder().username(request.getUsername())
        .email(email)
        .password(passwordEncoder.encode(request.getPassword()))
        .role("STUDENT")
        .createdAt(LocalDateTime.now())
        .build();
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Lost a race with a concurrent registration: the unique constraints caught it
            if (userRepository.existsByEmailIgnoreCase(email)) {
                throw new RuntimeException("Email already exists");
            }
            throw new RuntimeException("Username already exists");
        }
        return AuthResponse.builder()
            .id(user.getId())
            .token(token)
            .username(user.getUsername())
            .email(user.getEmail())
            .role(user.getRole())
            .build();
    }

    public AuthResponse login(LoginRequest request){
        User user = userRepository.findByEmailNormalized(request.getEmail())
            .orElseThrow(() -> new RuntimeException("Invalid credentials"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new RuntimeException("Invalid credentials");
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
