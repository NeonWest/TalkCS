package com.talkcs.backend.security;

import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class UserLoader implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return userRepository.findByEmail(email)
                .map(UserLoader::toDetails)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + email));
    }

    /**
     * Loads the user a JWT belongs to, refusing tokens issued before the user's last
     * password change, so a reset signs out every other session.
     */
    public UserDetails loadUserForToken(String email, Instant issuedAt) throws UsernameNotFoundException {
        return userRepository.findByEmail(email)
                .filter(user -> user.acceptsTokenIssuedAt(issuedAt))
                .map(UserLoader::toDetails)
                .orElseThrow(() -> new UsernameNotFoundException("No valid session for: " + email));
    }

    private static UserDetails toDetails(User user) {
        return org.springframework.security.core.userdetails.User
                .withUsername(user.getEmail())
                .password(user.getPassword())
                .roles(user.getRole())
                .build();
    }
}
