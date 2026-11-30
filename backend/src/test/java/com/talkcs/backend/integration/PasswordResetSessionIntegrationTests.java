package com.talkcs.backend.integration;

import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.UserRepository;
import com.talkcs.backend.security.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A password reset signs out every session whose token was issued before it. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PasswordResetSessionIntegrationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtils jwtUtils;
    @Autowired private UserRepository userRepository;

    private User user() {
        return userRepository.save(User.builder().username("resetter").email("resetter@t.com")
            .password("x").role("STUDENT").createdAt(LocalDateTime.now()).build());
    }

    @Test
    void tokenFromBeforeTheReset_getsUnauthorized() throws Exception {
        User user = user();
        String oldToken = jwtUtils.generateToken(user.getEmail());
        mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer " + oldToken))
            .andExpect(status().isOk());

        // The reset happens after the token was issued
        user.setPasswordChangedAt(Instant.now().plusSeconds(5).truncatedTo(ChronoUnit.SECONDS));
        userRepository.saveAndFlush(user);

        mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer " + oldToken))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void loginRightAfterTheReset_works() throws Exception {
        User user = user();
        user.setPasswordChangedAt(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        userRepository.saveAndFlush(user);

        String newToken = jwtUtils.generateToken(user.getEmail());

        mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer " + newToken))
            .andExpect(status().isOk());
    }
}
