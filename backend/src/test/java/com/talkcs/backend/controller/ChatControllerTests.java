package com.talkcs.backend.controller;

import com.talkcs.backend.security.JwtAuthFilter;
import com.talkcs.backend.security.JwtUtils;
import com.talkcs.backend.service.ChatService;
import com.talkcs.backend.testsupport.SecurityTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import com.talkcs.backend.dto.ChatConversationResponse;
import org.springframework.security.access.AccessDeniedException;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChatController.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class ChatControllerTests {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private ChatService chatService;
    @MockitoBean private JwtUtils jwtUtils;
    @MockitoBean private JwtAuthFilter jwtAuthFilter;
    @MockitoBean private UserDetailsService userDetailsService;

    @BeforeEach
    void auth() {
        SecurityTestSupport.setAuth("me@t.com");
    }
    @AfterEach
    void clearAuth() { SecurityTestSupport.clear(); }

    @Test
    void getConversations_returns200() throws Exception {
        when(chatService.getConversationsForCurrentUser()).thenReturn(List.of());
        mockMvc.perform(get("/api/chat/conversations")).andExpect(status().isOk());
    }

    @Test
    void getUnreadCount_returns200() throws Exception {
        when(chatService.getUnreadCountForCurrentUser()).thenReturn(2L);
        mockMvc.perform(get("/api/chat/unread-count"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.count").value(2));
    }

    @Test
    void getMessages_returns200() throws Exception {
        when(chatService.readMessages(1L)).thenReturn(List.of());
        mockMvc.perform(get("/api/chat/conversations/1/messages")).andExpect(status().isOk());
    }

    @Test
    void getMessages_ofForeignConversation_returns403() throws Exception {
        when(chatService.readMessages(2L)).thenThrow(new AccessDeniedException("Not a participant"));
        mockMvc.perform(get("/api/chat/conversations/2/messages")).andExpect(status().isForbidden());
    }

    @Test
    void openConversation_returnsConversation() throws Exception {
        when(chatService.openConversation("bob")).thenReturn(
            ChatConversationResponse.builder().id(3L).otherUsername("bob").unreadCount(0).build());
        mockMvc.perform(post("/api/chat/conversations/open/bob"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(3))
            .andExpect(jsonPath("$.otherUsername").value("bob"));
    }
}
