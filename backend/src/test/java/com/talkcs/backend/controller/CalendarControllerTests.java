package com.talkcs.backend.controller;

import com.talkcs.backend.security.JwtAuthFilter;
import com.talkcs.backend.security.JwtUtils;
import com.talkcs.backend.service.CalendarService;
import com.talkcs.backend.testsupport.MethodSecurityTestConfig;
import com.talkcs.backend.testsupport.SecurityTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import com.talkcs.backend.dto.CalendarEventProposalResponse;
import org.springframework.http.MediaType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CalendarController.class)
@Import(MethodSecurityTestConfig.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class CalendarControllerTests {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private CalendarService calendarService;
    @MockitoBean private JwtUtils jwtUtils;
    @MockitoBean private JwtAuthFilter jwtAuthFilter;
    @MockitoBean private UserDetailsService userDetailsService;

    @BeforeEach
    void auth() { SecurityTestSupport.setAuth("me@t.com"); }
    @AfterEach
    void clearAuth() { SecurityTestSupport.clear(); }

    @Test
    void getEventsByMonth_returns200() throws Exception {
        when(calendarService.getEventsByMonth(eq(2026), eq(5), any(), any())).thenReturn(Map.of("events", java.util.List.of()));
        mockMvc.perform(get("/api/calendar").param("year", "2026").param("month", "5"))
            .andExpect(status().isOk());
    }

    @Test
    void getEvents_withoutMonth_returnsAllVisibleEvents() throws Exception {
        when(calendarService.getAllVisibleEvents(any(), any())).thenReturn(Map.of("events", java.util.List.of()));
        mockMvc.perform(get("/api/calendar")).andExpect(status().isOk());
        verify(calendarService).getAllVisibleEvents(null, "me@t.com");
        verify(calendarService, never()).getEventsByMonth(anyInt(), anyInt(), any(), any());
    }

    @Test
    void getUpcoming_returns200() throws Exception {
        when(calendarService.getUpcomingEvents(any(), anyInt())).thenReturn(Map.of("events", java.util.List.of()));
        mockMvc.perform(get("/api/calendar/upcoming")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void approveProposal_returns403ForStudent() throws Exception {
        mockMvc.perform(put("/api/calendar/proposals/1/approve")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void getPendingProposals_returns403ForStudent() throws Exception {
        mockMvc.perform(get("/api/calendar/proposals")).andExpect(status().isForbidden());
    }

    @Test
    void rejectProposal_withNote_passesTheNote() throws Exception {
        SecurityTestSupport.setAuth("prof@t.com", "PROFESSOR");
        when(calendarService.rejectProposal(eq(7L), any())).thenReturn(new CalendarEventProposalResponse());
        mockMvc.perform(put("/api/calendar/proposals/7/reject")
                .contentType(MediaType.APPLICATION_JSON).content("{\"adminNote\": \"Duplicate event\"}"))
            .andExpect(status().isOk());
        verify(calendarService).rejectProposal(7L, "Duplicate event");
    }

    @Test
    void rejectProposal_withoutBody_hasNoNote() throws Exception {
        SecurityTestSupport.setAuth("prof@t.com", "PROFESSOR");
        when(calendarService.rejectProposal(eq(8L), any())).thenReturn(new CalendarEventProposalResponse());
        mockMvc.perform(put("/api/calendar/proposals/8/reject")).andExpect(status().isOk());
        verify(calendarService).rejectProposal(8L, null);
    }

    @Test
    void approveProposal_nonPending_returns400() throws Exception {
        SecurityTestSupport.setAuth("prof@t.com", "PROFESSOR");
        when(calendarService.approveProposal(3L))
            .thenThrow(new RuntimeException("Only pending proposals can be approved or rejected"));
        mockMvc.perform(put("/api/calendar/proposals/3/approve"))
            .andExpect(status().isBadRequest())
            .andExpect(content().string("Only pending proposals can be approved or rejected"));
    }

    @Test
    void rejectProposal_nonPending_returns400() throws Exception {
        SecurityTestSupport.setAuth("prof@t.com", "PROFESSOR");
        when(calendarService.rejectProposal(eq(3L), any()))
            .thenThrow(new RuntimeException("Only pending proposals can be approved or rejected"));
        mockMvc.perform(put("/api/calendar/proposals/3/reject")).andExpect(status().isBadRequest());
    }

    @Test
    void createEvent_archivedCategory_returns400() throws Exception {
        when(calendarService.createEvent(any(), eq("me@t.com"))).thenThrow(new RuntimeException("Category is archived"));
        mockMvc.perform(post("/api/calendar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"t\",\"eventType\":\"EXAM\",\"categoryId\":9}"))
            .andExpect(status().isBadRequest())
            .andExpect(content().string("Category is archived"));
    }

    @Test
    void createEvent_titleTooLong_returns400WithoutCallingService() throws Exception {
        mockMvc.perform(post("/api/calendar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"" + "x".repeat(256) + "\",\"eventType\":\"EXAM\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(content().string(org.hamcrest.Matchers.startsWith("title: ")));
        verifyNoInteractions(calendarService);
    }

    @Test
    void submitProposal_archivedCategory_returns400() throws Exception {
        when(calendarService.submitProposal(any(), eq("me@t.com"))).thenThrow(new RuntimeException("Category is archived"));
        mockMvc.perform(post("/api/calendar/proposals").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"t\",\"eventType\":\"EXAM\",\"categoryId\":9}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void deleteEvent_unauthorized_returns400() throws Exception {
        doThrow(new RuntimeException("Unauthorized")).when(calendarService).deleteEvent(4L, "me@t.com");
        mockMvc.perform(delete("/api/calendar/4")).andExpect(status().isBadRequest());
    }
}
