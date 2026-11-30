package com.talkcs.backend.integration;

import com.talkcs.backend.security.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** URL authorization rules in SecurityConfig, exercised through the real filter chain. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityRulesIntegrationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtils jwtUtils;

    @Test
    void me_requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void userSearch_requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/users/search").param("q", "a")).andExpect(status().isUnauthorized());
    }

    @Test
    void bookmarks_requireAuthentication() throws Exception {
        mockMvc.perform(get("/api/users/someone/bookmarks")).andExpect(status().isUnauthorized());
    }

    @Test
    void badges_arePublic() throws Exception {
        int status = mockMvc.perform(get("/api/users/someone/badges")).andReturn().getResponse().getStatus();
        assertThat(status).isNotIn(401, 403);
    }

    @Test
    void publicProfile_staysPublic() throws Exception {
        int status = mockMvc.perform(get("/api/users/someone")).andReturn().getResponse().getStatus();
        assertThat(status).isNotIn(401, 403);
    }

    @Test
    void validTokenForDeletedUser_getsUnauthorized_notServerError() throws Exception {
        String token = jwtUtils.generateToken("no-such-user@example.com");

        mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isUnauthorized());
    }
}
