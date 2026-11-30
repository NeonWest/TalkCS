package com.talkcs.backend.service;

import com.talkcs.backend.dto.AuthResponse;
import com.talkcs.backend.dto.LoginRequest;
import com.talkcs.backend.dto.RegisterRequest;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.UserRepository;
import com.talkcs.backend.security.JwtUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    static final String DELETED_USER_PREFIX = "deleted_user_";

    /** Fixed paths under /api/users/ that a profile with this name could never reach. */
    static final java.util.Set<String> RESERVED_USERNAMES = java.util.Set.of("me", "search", "leaderboard");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final EmailVerificationService emailVerificationService;

    /**
     * Starts a registration: no account exists until the emailed link is confirmed, so an
     * unconfirmed attempt reserves neither the email nor the username. Returns the stored email.
     */
    public String register(RegisterRequest request){
        // AdminService.deleteUser renames deleted accounts to deleted_user_<id>
        String lowerName = request.getUsername().toLowerCase(Locale.ROOT);
        if (lowerName.startsWith(DELETED_USER_PREFIX) || RESERVED_USERNAMES.contains(lowerName)) {
            throw new RuntimeException("This username is reserved");
        }
        String email = normalizeEmail(request.getEmail());
        if(userRepository.existsByEmailIgnoreCase(email)){
            throw new RuntimeException("Email already exists");
        }
        if(userRepository.existsByUsername(request.getUsername())){
            throw new RuntimeException("Username already exists");
        }
        emailVerificationService.startRegistration(
            request.getUsername(), email, passwordEncoder.encode(request.getPassword()));
        return email;
    }

    public AuthResponse login(LoginRequest request){
        User user = userRepository.findByEmailNormalized(request.getEmail()).orElse(null);
        if (user == null) {
            // Registered but not confirmed yet: told only to someone who knows the password
            if (emailVerificationService.isPending(request.getEmail(), request.getPassword())) {
                throw new EmailNotVerifiedException();
            }
            throw new RuntimeException("Invalid credentials");
        }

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
