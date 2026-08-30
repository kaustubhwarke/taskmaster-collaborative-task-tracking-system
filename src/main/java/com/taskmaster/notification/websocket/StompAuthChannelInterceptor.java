package com.taskmaster.notification.websocket;

import com.taskmaster.security.CustomUserDetailsService;
import com.taskmaster.security.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Authenticates the STOMP CONNECT frame using the same JWT scheme as the REST API — clients send
 * {@code Authorization: Bearer <token>} as a STOMP header instead of a separate WS-only scheme.
 */
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtTokenProvider jwtTokenProvider;
    private final CustomUserDetailsService userDetailsService;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        // MessageHeaderAccessor.getAccessor(...) — not StompHeaderAccessor.wrap(...) — returns
        // the actual mutable accessor bound to this in-flight message; wrap() builds a fresh
        // accessor over a read view of the headers, so mutations made through it (setUser below)
        // are not guaranteed to propagate back onto the message that continues through the
        // channel. This is the pattern Spring's own STOMP interceptor examples use specifically
        // because they need a mutation, not just a read, of the message passing through.
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
            String authHeader = firstHeader(accessor, "Authorization");
            String token = extractToken(authHeader);
            if (StringUtils.hasText(token) && jwtTokenProvider.isValid(token)) {
                var userId = jwtTokenProvider.getUserId(token);
                var userDetails = userDetailsService.loadUserById(userId);
                var authentication = new UsernamePasswordAuthenticationToken(
                        userDetails, null, userDetails.getAuthorities());
                accessor.setUser(authentication);
            }
        }
        return message;
    }

    private String firstHeader(StompHeaderAccessor accessor, String name) {
        var values = accessor.getNativeHeader(name);
        return (values == null || values.isEmpty()) ? null : values.get(0);
    }

    private String extractToken(String authHeader) {
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring("Bearer ".length());
        }
        return null;
    }
}
