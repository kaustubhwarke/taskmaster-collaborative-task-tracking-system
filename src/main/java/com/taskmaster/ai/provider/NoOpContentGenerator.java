package com.taskmaster.ai.provider;

import com.taskmaster.ai.AiContentGenerator;
import com.taskmaster.ai.dto.AiGenerationRequest;
import com.taskmaster.ai.dto.AiGenerationResult;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Deterministic, templated fallback — the default provider (no external API key required) and
 * the resilience fallback when a real provider times out or errors.
 */
@Component
public class NoOpContentGenerator implements AiContentGenerator {

    public static final String NAME = "noop";

    @Override
    public String getProviderName() {
        return NAME;
    }

    @Override
    public CompletableFuture<AiGenerationResult> generateDescription(AiGenerationRequest request) {
        String title = StringUtils.hasText(request.title()) ? request.title() : "this task";
        String hints = StringUtils.hasText(request.hints()) ? " Additional context: " + request.hints() : "";
        String text = "Complete " + title + "." + hints
                + " Define the acceptance criteria, note any dependencies, and update the status"
                + " once work begins.";
        return CompletableFuture.completedFuture(new AiGenerationResult(text, NAME, Instant.now()));
    }
}
