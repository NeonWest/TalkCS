package com.talkcs.backend.controller;

import com.talkcs.backend.security.JwtAuthFilter;
import com.talkcs.backend.security.JwtUtils;
import com.talkcs.backend.service.ResourceService;
import com.talkcs.backend.dto.ResourceDownload;
import org.springframework.security.test.context.support.WithMockUser;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ResourceController.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class ResourceControllerTests {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private ResourceService resourceService;
    @MockitoBean private JwtUtils jwtUtils;
    @MockitoBean private JwtAuthFilter jwtAuthFilter;
    @MockitoBean private UserDetailsService userDetailsService;

    @Test
    void getByCategory_returns200() throws Exception {
        when(resourceService.getResourcesByCategory(1L)).thenReturn(List.of());
        mockMvc.perform(get("/api/resources").param("categoryId", "1"))
            .andExpect(status().isOk());
    }

    @Test
    void trending_returns200() throws Exception {
        when(resourceService.getTrendingResources(anyInt())).thenReturn(List.of());
        mockMvc.perform(get("/api/resources/trending")).andExpect(status().isOk());
    }

    @Test
    void delete_returns204() throws Exception {
        mockMvc.perform(delete("/api/resources/1")).andExpect(status().isNoContent());
        verify(resourceService).deleteResource(1L);
    }

    @Test
    @WithMockUser
    void download_existingFile_isSentAsAttachment() throws Exception {
        when(resourceService.getDownload(1L))
            .thenReturn(new ResourceDownload("pdf-bytes".getBytes(), "notes.pdf", "application/pdf"));

        mockMvc.perform(get("/api/resources/1/download"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", "application/pdf"))
            .andExpect(header().string("Content-Disposition", containsString("notes.pdf")))
            .andExpect(content().string("pdf-bytes"));
    }

    @Test
    @WithMockUser
    void download_withoutStoredType_isSentAsOctetStream() throws Exception {
        when(resourceService.getDownload(2L)).thenReturn(new ResourceDownload("x".getBytes(), "data.bin", null));

        mockMvc.perform(get("/api/resources/2/download"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", "application/octet-stream"));
    }

    @Test
    @WithMockUser
    void download_fileMissing_returns404() throws Exception {
        when(resourceService.getDownload(3L))
            .thenReturn(new ResourceDownload(null, "gone.pdf", "application/pdf"));

        mockMvc.perform(get("/api/resources/3/download")).andExpect(status().isNotFound());
    }
}
