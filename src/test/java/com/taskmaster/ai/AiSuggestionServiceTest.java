package com.taskmaster.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.taskmaster.ai.dto.AiGenerationRequest;
import com.taskmaster.ai.dto.AiGenerationResult;
import com.taskmaster.ai.provider.NoOpContentGenerator;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

class AiSuggestionServiceTest {

    @Test
    void suggestDescription_returnsActiveGeneratorResultOnSuccess() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        properties.setProvider("openai");
        AiContentGenerator active = mock(AiContentGenerator.class);
        NoOpContentGenerator fallback = new NoOpContentGenerator();
        AiGenerationResult expected = new AiGenerationResult("generated", "openai", Instant.now());
        when(active.generateDescription(any())).thenReturn(CompletableFuture.completedFuture(expected));

        AiSuggestionService service = new AiSuggestionService(properties, active, fallback);
        AiGenerationResult result = service.suggestDescription(new AiGenerationRequest("t", "h"));

        assertThat(result).isEqualTo(expected);
    }

    @Test
    void suggestDescription_fallsBackToNoOpWhenActiveGeneratorFails() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        properties.setProvider("openai");
        AiContentGenerator active = mock(AiContentGenerator.class);
        when(active.getProviderName()).thenReturn("openai");
        CompletableFuture<AiGenerationResult> failed = new CompletableFuture<>();
        failed.completeExceptionally(new RuntimeException("provider down"));
        when(active.generateDescription(any())).thenReturn(failed);
        NoOpContentGenerator fallback = new NoOpContentGenerator();

        AiSuggestionService service = new AiSuggestionService(properties, active, fallback);
        AiGenerationResult result = service.suggestDescription(new AiGenerationRequest("t", "h"));

        assertThat(result.providerName()).isEqualTo("noop");
    }

    @Test
    void status_reflectsEnabledFlagAndActiveProviderName() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        AiContentGenerator active = mock(AiContentGenerator.class);
        when(active.getProviderName()).thenReturn("openai");

        AiSuggestionService service = new AiSuggestionService(properties, active, new NoOpContentGenerator());

        var status = service.status();
        assertThat(status.enabled()).isTrue();
        assertThat(status.activeProvider()).isEqualTo("openai");
    }
}
