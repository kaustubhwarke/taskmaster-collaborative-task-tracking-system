package com.taskmaster.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

class TokenHasherTest {

    private final TokenHasher tokenHasher = new TokenHasher();

    @Test
    void generateRawToken_producesDistinctValues() {
        String a = tokenHasher.generateRawToken();
        String b = tokenHasher.generateRawToken();

        assertThat(a).isNotBlank();
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void hash_isDeterministicForSameInput() {
        String raw = "some-raw-token-value";

        assertThat(tokenHasher.hash(raw)).isEqualTo(tokenHasher.hash(raw));
    }

    @Test
    void hash_differsForDifferentInput() {
        assertThat(tokenHasher.hash("token-a")).isNotEqualTo(tokenHasher.hash("token-b"));
    }

    @Test
    void hash_neverEqualsRawInput() {
        String raw = "some-raw-token-value";

        assertThat(tokenHasher.hash(raw)).isNotEqualTo(raw);
    }

    @Test
    void hash_wrapsNoSuchAlgorithmExceptionAsIllegalState() {
        // SHA-256 is mandatory per the JCA spec and never actually missing on a real JVM; static-
        // mock MessageDigest to deterministically exercise this otherwise-unreachable catch block.
        try (MockedStatic<MessageDigest> mocked = Mockito.mockStatic(MessageDigest.class)) {
            mocked.when(() -> MessageDigest.getInstance("SHA-256"))
                    .thenThrow(new NoSuchAlgorithmException("simulated"));

            assertThatThrownBy(() -> tokenHasher.hash("anything"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("SHA-256 not available");
        }
    }
}
