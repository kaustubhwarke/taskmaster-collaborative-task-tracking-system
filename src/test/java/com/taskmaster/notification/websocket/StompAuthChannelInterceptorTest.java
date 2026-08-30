package com.taskmaster.notification.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.taskmaster.security.CustomUserDetailsService;
import com.taskmaster.security.JwtTokenProvider;
import com.taskmaster.security.UserPrincipal;
import com.taskmaster.user.domain.User;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

@ExtendWith(MockitoExtension.class)
class StompAuthChannelInterceptorTest {

    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private CustomUserDetailsService userDetailsService;

    private StompAuthChannelInterceptor interceptor;

    @Test
    void connect_withValidToken_attachesPrincipal() {
        interceptor = new StompAuthChannelInterceptor(jwtTokenProvider, userDetailsService);
        UUID userId = UUID.randomUUID();
        when(jwtTokenProvider.isValid("good-token")).thenReturn(true);
        when(jwtTokenProvider.getUserId("good-token")).thenReturn(userId);
        User user = User.builder().email("u@example.com").fullName("U").build();
        user.setId(userId);
        when(userDetailsService.loadUserById(userId)).thenReturn(new UserPrincipal(user));

        Message<byte[]> message = connectMessageWithAuthHeader("Bearer good-token");

        Message<?> result = interceptor.preSend(message, null);

        assertThat(StompHeaderAccessor.wrap(result).getUser()).isNotNull();
    }

    @Test
    void connect_withInvalidToken_doesNotAttachPrincipal() {
        interceptor = new StompAuthChannelInterceptor(jwtTokenProvider, userDetailsService);
        when(jwtTokenProvider.isValid("bad-token")).thenReturn(false);

        Message<byte[]> message = connectMessageWithAuthHeader("Bearer bad-token");
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);

        interceptor.preSend(message, null);

        assertThat(accessor.getUser()).isNull();
    }

    @Test
    void connect_withoutAuthorizationHeader_doesNotAttachPrincipal() {
        interceptor = new StompAuthChannelInterceptor(jwtTokenProvider, userDetailsService);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        interceptor.preSend(message, null);

        assertThat(StompHeaderAccessor.wrap(message).getUser()).isNull();
    }

    @Test
    void nonConnectFrame_isPassedThroughUnchanged() {
        interceptor = new StompAuthChannelInterceptor(jwtTokenProvider, userDetailsService);
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SEND);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, null);

        assertThat(result).isSameAs(message);
    }

    private Message<byte[]> connectMessageWithAuthHeader(String headerValue) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", headerValue);
        // Mirrors how the real STOMP pipeline builds the message: headers must stay mutable so
        // the interceptor's accessor.setUser(...) call actually persists back onto this message,
        // matching production behavior (StompSubProtocolHandler does the same before dispatch).
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
