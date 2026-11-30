package com.talkcs.backend.security;

import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.security.Principal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** CONNECT frames are authenticated with the JWT; private topics only accept their owner. */
@ExtendWith(MockitoExtension.class)
class WebSocketAuthInterceptorTests {

    @Mock private JwtUtils jwtUtils;
    @Mock private UserRepository userRepository;
    @InjectMocks private WebSocketAuthInterceptor interceptor;

    private final MessageChannel channel = mock(MessageChannel.class);

    private Message<byte[]> frame(StompCommand command, String authHeader, Principal user, String destination) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        if (authHeader != null) accessor.addNativeHeader("Authorization", authHeader);
        if (user != null) accessor.setUser(user);
        if (destination != null) accessor.setDestination(destination);
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private Principal userOf(Message<?> message) {
        return StompHeaderAccessor.wrap(message).getUser();
    }

    private Principal principal(String email) {
        return new UsernamePasswordAuthenticationToken(email, null, List.of());
    }

    @Test
    void connect_withValidToken_setsThePrincipal() {
        when(jwtUtils.validateToken("good")).thenReturn(true);
        when(jwtUtils.getUserNameFromToken("good")).thenReturn("me@t.com");
        when(userRepository.findByEmail("me@t.com")).thenReturn(Optional.of(User.builder().id(1L).email("me@t.com").build()));

        Message<?> out = interceptor.preSend(frame(StompCommand.CONNECT, "Bearer good", null, null), channel);

        assertThat(userOf(out)).isNotNull();
        assertThat(userOf(out).getName()).isEqualTo("me@t.com");
    }

    @Test
    void connect_withTokenIssuedBeforePasswordReset_staysAnonymous() {
        java.time.Instant reset = java.time.Instant.parse("2026-11-30T12:00:00Z");
        when(jwtUtils.validateToken("old")).thenReturn(true);
        when(jwtUtils.getUserNameFromToken("old")).thenReturn("me@t.com");
        when(jwtUtils.getIssuedAtFromToken("old")).thenReturn(reset.minusSeconds(60));
        when(userRepository.findByEmail("me@t.com")).thenReturn(Optional.of(
            User.builder().id(1L).email("me@t.com").passwordChangedAt(reset).build()));

        Message<?> out = interceptor.preSend(frame(StompCommand.CONNECT, "Bearer old", null, null), channel);

        assertThat(userOf(out)).isNull();
    }

    @Test
    void connect_withInvalidToken_staysAnonymous() {
        when(jwtUtils.validateToken("bad")).thenReturn(false);

        Message<?> out = interceptor.preSend(frame(StompCommand.CONNECT, "Bearer bad", null, null), channel);

        assertThat(userOf(out)).isNull();
    }

    @Test
    void connect_withoutToken_staysAnonymous() {
        Message<?> out = interceptor.preSend(frame(StompCommand.CONNECT, null, null, null), channel);
        assertThat(userOf(out)).isNull();
    }

    @Test
    void subscribe_toOwnPrivateTopic_isAllowed() {
        when(userRepository.findByEmail("me@t.com")).thenReturn(Optional.of(User.builder().id(1L).email("me@t.com").build()));

        Message<?> out = interceptor.preSend(
            frame(StompCommand.SUBSCRIBE, null, principal("me@t.com"), "/topic/user/1/messages"), channel);

        assertThat(out).isNotNull();
    }

    @Test
    void subscribe_toAnotherUsersPrivateTopic_isBlocked() {
        when(userRepository.findByEmail("me@t.com")).thenReturn(Optional.of(User.builder().id(1L).email("me@t.com").build()));

        Message<?> out = interceptor.preSend(
            frame(StompCommand.SUBSCRIBE, null, principal("me@t.com"), "/topic/user/2/messages"), channel);

        assertThat(out).isNull();
    }

    @Test
    void subscribe_toPrivateTopic_withoutAuthentication_isBlocked() {
        Message<?> out = interceptor.preSend(
            frame(StompCommand.SUBSCRIBE, null, null, "/topic/user/1/messages"), channel);

        assertThat(out).isNull();
    }

    @Test
    void subscribe_toPublicTopic_isAllowed() {
        Message<?> out = interceptor.preSend(
            frame(StompCommand.SUBSCRIBE, null, null, "/topic/post/5"), channel);

        assertThat(out).isNotNull();
    }

    @Test
    void subscribe_withWildcardDestination_isBlocked_evenWhenAuthenticated() {
        assertThat(interceptor.preSend(
            frame(StompCommand.SUBSCRIBE, null, principal("me@t.com"), "/topic/user/*/messages"), channel)).isNull();
        assertThat(interceptor.preSend(
            frame(StompCommand.SUBSCRIBE, null, principal("me@t.com"), "/topic/user/**"), channel)).isNull();
        assertThat(interceptor.preSend(
            frame(StompCommand.SUBSCRIBE, null, null, "/topic/**"), channel)).isNull();
        verifyNoInteractions(userRepository);
    }

    @Test
    void subscribe_toPrivateTopicPrefixWithoutId_isBlocked() {
        assertThat(interceptor.preSend(
            frame(StompCommand.SUBSCRIBE, null, principal("me@t.com"), "/topic/user/"), channel)).isNull();
    }

    @Test
    void subscribe_toPrivateTopic_byUnknownPrincipal_isBlocked() {
        when(userRepository.findByEmail("ghost@t.com")).thenReturn(Optional.empty());

        assertThat(interceptor.preSend(
            frame(StompCommand.SUBSCRIBE, null, principal("ghost@t.com"), "/topic/user/1/messages"), channel)).isNull();
    }

    @Test
    void send_toAppDestination_withAuthentication_isAllowed() {
        Message<?> out = interceptor.preSend(
            frame(StompCommand.SEND, null, principal("me@t.com"), "/app/chat.send"), channel);

        assertThat(out).isNotNull();
    }

    @Test
    void send_toAppDestination_withoutAuthentication_isBlocked() {
        assertThat(interceptor.preSend(
            frame(StompCommand.SEND, null, null, "/app/chat.send"), channel)).isNull();
    }

    @Test
    void send_directlyToBrokerTopic_isBlocked_evenWhenAuthenticated() {
        assertThat(interceptor.preSend(
            frame(StompCommand.SEND, null, principal("me@t.com"), "/topic/user/2/messages"), channel)).isNull();
        assertThat(interceptor.preSend(
            frame(StompCommand.SEND, null, principal("me@t.com"), "/topic/post/5"), channel)).isNull();
    }

    @Test
    void send_withoutDestination_isBlocked() {
        assertThat(interceptor.preSend(
            frame(StompCommand.SEND, null, principal("me@t.com"), null), channel)).isNull();
    }
}
