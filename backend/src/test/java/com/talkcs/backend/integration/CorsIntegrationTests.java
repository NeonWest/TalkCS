package com.talkcs.backend.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.base-url=https://talkcs.example.org")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CorsIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void preflight_fromConfiguredFrontend_isAllowed() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                .header("Origin", "https://talkcs.example.org")
                .header("Access-Control-Request-Method", "POST"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", "https://talkcs.example.org"));
    }

    @Test
    void preflight_fromLocalDevServer_isAllowed() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    void preflight_fromUnknownOrigin_isRejected() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                .header("Origin", "https://evil.example.com")
                .header("Access-Control-Request-Method", "POST"))
            .andExpect(status().isForbidden())
            .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    /**
     * Behind Render's HTTPS proxy the app sees plain http, so without the forwarded headers a
     * page's own POST looked cross-origin and was refused unless its address was app.base-url.
     * Both the custom domain and the onrender.com address must work.
     */
    @Test
    void sameSitePostThroughTheProxy_isNotRejectedAsCrossOrigin() throws Exception {
        for (String host : new String[]{"talkcs.onrender.com", "talkcs.example.org"}) {
            mockMvc.perform(post("/api/auth/login")
                    .header("Origin", "https://" + host)
                    .header("X-Forwarded-Proto", "https")
                    .header("X-Forwarded-Host", host)
                    .header("X-Forwarded-Port", "443")
                    .contentType("application/json")
                    .content("{\"email\":\"nobody@example.org\",\"password\":\"wrong-password\"}"))
                // a failed login (400), not a CORS rejection (403)
                .andExpect(status().isBadRequest());
        }
    }

    @Test
    void postFromAnotherSite_isStillRejected() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                .header("Origin", "https://evil.example.com")
                .header("X-Forwarded-Proto", "https")
                .header("X-Forwarded-Host", "talkcs.onrender.com")
                .contentType("application/json")
                .content("{\"email\":\"nobody@example.org\",\"password\":\"wrong-password\"}"))
            .andExpect(status().isForbidden());
    }
}
