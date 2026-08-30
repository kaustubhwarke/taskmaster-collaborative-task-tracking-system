package com.taskmaster.ai;

import com.taskmaster.ai.provider.NoOpContentGenerator;
import com.taskmaster.ai.provider.OpenAiContentGenerator;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Resolves the active {@link AiContentGenerator} strategy from {@code taskmaster.ai.provider}.
 * Both concrete providers stay registered as ordinary beans (so {@code NoOpContentGenerator} is
 * always available to {@code AiSuggestionService} as the resilience fallback, independent of
 * which one is "active"); this bean is just the swap point selecting the primary attempt.
 */
@Configuration
@RequiredArgsConstructor
public class AiConfig {

    private final AiProperties properties;
    private final NoOpContentGenerator noOpContentGenerator;
    private final OpenAiContentGenerator openAiContentGenerator;

    @Bean("activeAiContentGenerator")
    public AiContentGenerator activeAiContentGenerator() {
        if (!properties.isEnabled()) {
            return noOpContentGenerator;
        }
        return switch (properties.getProvider().toLowerCase()) {
            case "openai" -> openAiContentGenerator;
            default -> noOpContentGenerator;
        };
    }
}
