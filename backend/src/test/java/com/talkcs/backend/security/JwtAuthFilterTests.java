package com.talkcs.backend.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** The JWT filter authenticates valid tokens and degrades to anonymous for anything else. */
@ExtendWith(MockitoExtension.class)
class JwtAuthFilterTests {

    @Mock private JwtUtils jwtUtils;
    @Mock private UserDetailsService userDetailsService;
    @Mock private FilterChain chain;
    @InjectMocks private JwtAuthFilter filter;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletRequest requestWith(String authHeader) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/users/me");
        if (authHeader != null) request.addHeader("Authorization", authHeader);
        return request;
    }

    @Test
    void validToken_forExistingUser_authenticates() throws Exception {
        when(jwtUtils.validateToken("good")).thenReturn(true);
        when(jwtUtils.getUserNameFromToken("good")).thenReturn("me@t.com");
        when(userDetailsService.loadUserByUsername("me@t.com"))
            .thenReturn(new User("me@t.com", "x", List.of()));
        MockHttpServletRequest request = requestWith("Bearer good");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName()).isEqualTo("me@t.com");
    }

    @Test
    void validToken_forDeletedUser_continuesUnauthenticated() throws Exception {
        when(jwtUtils.validateToken("stale")).thenReturn(true);
        when(jwtUtils.getUserNameFromToken("stale")).thenReturn("gone@t.com");
        when(userDetailsService.loadUserByUsername("gone@t.com"))
            .thenThrow(new UsernameNotFoundException("gone"));
        MockHttpServletRequest request = requestWith("Bearer stale");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void invalidToken_continuesUnauthenticated() throws Exception {
        when(jwtUtils.validateToken("bad")).thenReturn(false);
        MockHttpServletRequest request = requestWith("Bearer bad");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verifyNoInteractions(userDetailsService);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void missingHeader_continuesUnauthenticated() throws Exception {
        MockHttpServletRequest request = requestWith(null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verifyNoInteractions(jwtUtils, userDetailsService);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
