package com.talkcs.backend.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The backend serves the compiled frontend (here: the fixtures in
 * src/test/resources/static) and answers client-side routes with index.html.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SpaIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void root_servesIndexHtml_withoutAuthentication() throws Exception {
        // Spring Boot's welcome page support forwards "/" to index.html (MockMvc does
        // not execute forwards; a real server then serves the file).
        mockMvc.perform(get("/"))
            .andExpect(status().isOk())
            .andExpect(result -> assertTrue(
                "index.html".equals(result.getResponse().getForwardedUrl())
                    || result.getResponse().getContentAsString().contains("spa-index"),
                "/ must serve or forward to index.html"));
    }

    @Test
    void clientSideRoute_servesIndexHtml_withoutAuthentication() throws Exception {
        mockMvc.perform(get("/post/5"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
            .andExpect(content().string(containsString("spa-index")));
    }

    @Test
    void nestedClientSideRoute_servesIndexHtml() throws Exception {
        mockMvc.perform(get("/profile/anna_kovacs/badges"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("spa-index")));
    }

    @Test
    void existingAsset_isServedAsItIs() throws Exception {
        mockMvc.perform(get("/assets/app.js"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("spa-asset")))
            .andExpect(content().string(not(containsString("spa-index"))));
    }

    @Test
    void unknownApiPath_withoutToken_isUnauthorizedJson() throws Exception {
        mockMvc.perform(get("/api/does-not-exist"))
            .andExpect(status().isUnauthorized())
            .andExpect(content().string(containsString("Unauthorized")));
    }

    @Test
    void unknownApiPath_withAuthentication_isNotFound_notTheFrontend() throws Exception {
        mockMvc.perform(get("/api/does-not-exist").with(user("someone@test.com")))
            .andExpect(status().isNotFound())
            .andExpect(content().string(not(containsString("spa-index"))));
    }

    @Test
    void unknownWebSocketPath_isNotTheFrontend() throws Exception {
        mockMvc.perform(get("/ws/does-not-exist/x/y"))
            .andExpect(content().string(not(containsString("spa-index"))));
    }
}
