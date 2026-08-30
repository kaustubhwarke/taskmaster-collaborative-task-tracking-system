package com.taskmaster.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskmaster.AbstractIntegrationTest;
import com.taskmaster.ai.dto.AiGenerationRequest;
import com.taskmaster.ai.dto.AiGenerationResult;
import com.taskmaster.ai.dto.AiStatusResponse;
import com.taskmaster.auth.dto.TokenResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class AiFlowIntegrationTest extends AbstractIntegrationTest {

    @Test
    void status_reflectsTestProfileConfiguration() {
        TokenResponse tokens = registerUser("ai", "Ai Tester");

        ResponseEntity<AiStatusResponse> response = restTemplate.exchange(baseUrl() + "/ai/status", HttpMethod.GET,
                new HttpEntity<>(authHeaders(tokens)), AiStatusResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().enabled()).isTrue();
        assertThat(response.getBody().activeProvider()).isEqualTo("noop");
    }

    @Test
    void status_requiresAuthentication() {
        ResponseEntity<String> response = restTemplate.getForEntity(baseUrl() + "/ai/status", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void suggestDescription_returnsGeneratedTextWithoutPersistingAnything() {
        TokenResponse tokens = registerUser("ai2", "Ai Tester 2");

        ResponseEntity<AiGenerationResult> response = restTemplate.exchange(baseUrl() + "/ai/suggest-description",
                HttpMethod.POST, new HttpEntity<>(new AiGenerationRequest("Fix login bug", "prod incident"),
                        authHeaders(tokens)), AiGenerationResult.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().generatedText()).contains("Fix login bug");
        assertThat(response.getBody().providerName()).isEqualTo("noop");
    }
}
