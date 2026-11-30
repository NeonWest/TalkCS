package com.talkcs.backend.security;

import com.talkcs.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    private static final String PRIVATE_TOPIC_PREFIX = "/topic/user/";
    private static final String APP_PREFIX = "/app/";

    private final JwtUtils jwtUtils;
    private final UserRepository userRepository;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) return message;

        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            authenticate(accessor);
            return message;
        }
        if (StompCommand.SUBSCRIBE.equals(command)) {
            return isSubscriptionAllowed(accessor) ? message : null;
        }
        if (StompCommand.SEND.equals(command)) {
            return isSendAllowed(accessor) ? message : null;
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) return;
        String token = authHeader.substring(7);
        if (!jwtUtils.validateToken(token)) return;
        String email = jwtUtils.getUserNameFromToken(token);
        Instant issuedAt = jwtUtils.getIssuedAtFromToken(token);
        userRepository.findByEmail(email)
                .filter(user -> user.acceptsTokenIssuedAt(issuedAt))
                .ifPresent(user ->
                accessor.setUser(new UsernamePasswordAuthenticationToken(user.getEmail(), null, List.of())));
    }

    private boolean isSubscriptionAllowed(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null) return false;
        // The simple broker matches subscriptions as Ant patterns, so a wildcard
        // (or other pattern syntax) would let a client listen to every user's topic.
        if (destination.contains("*") || destination.contains("?") || destination.contains("{")) {
            log.warn("Rejected pattern subscription to {}", destination);
            return false;
        }
        if (!destination.startsWith(PRIVATE_TOPIC_PREFIX)) return true;

        String email = principalName(accessor);
        if (email == null) {
            log.warn("Unauthenticated subscription attempt to {}", destination);
            return false;
        }
        // /topic/user/{id}/... -> ["", "topic", "user", "{id}", ...]
        String[] parts = destination.split("/");
        if (parts.length < 4 || parts[3].isEmpty()) return false;
        String targetUserId = parts[3];
        boolean authorized = userRepository.findByEmail(email)
                .map(user -> String.valueOf(user.getId()).equals(targetUserId))
                .orElse(false);
        if (!authorized) {
            log.warn("Unauthorized subscription attempt by {} to {}", email, destination);
        }
        return authorized;
    }

    private boolean isSendAllowed(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null || !destination.startsWith(APP_PREFIX)) {
            log.warn("Rejected SEND to {}", destination);
            return false;
        }
        if (principalName(accessor) == null) {
            log.warn("Rejected unauthenticated SEND to {}", destination);
            return false;
        }
        return true;
    }

    private static String principalName(StompHeaderAccessor accessor) {
        Principal user = accessor.getUser();
        return user != null ? user.getName() : null;
    }
}
