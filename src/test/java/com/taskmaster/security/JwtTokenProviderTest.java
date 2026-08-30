package com.taskmaster.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JwtTokenProviderTest {

    private JwtTokenProvider jwtTokenProvider;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("unit-test-secret-key-must-be-at-least-256-bits-long-0123456789ab");
        properties.setAccessTokenTtlMinutes(15);
        properties.setIssuer("taskmaster-api-test");
        jwtTokenProvider = new JwtTokenProvider(properties);
    }

    @Test
    void generatesAndValidatesToken() {
        UUID userId = UUID.randomUUID();
        String token = jwtTokenProvider.generateAccessToken(userId, "user@example.com");

        assertThat(jwtTokenProvider.isValid(token)).isTrue();
        assertThat(jwtTokenProvider.getUserId(token)).isEqualTo(userId);
    }

    @Test
    void rejectsTamperedToken() {
        String token = jwtTokenProvider.generateAccessToken(UUID.randomUUID(), "user@example.com");
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThat(jwtTokenProvider.isValid(tampered)).isFalse();
    }

    @Test
    void rejectsGarbageToken() {
        assertThat(jwtTokenProvider.isValid("not-a-jwt")).isFalse();
    }
}
