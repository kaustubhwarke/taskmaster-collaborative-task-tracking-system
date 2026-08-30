package com.taskmaster.ai;

import com.taskmaster.ai.dto.AiGenerationRequest;
import com.taskmaster.ai.dto.AiGenerationResult;
import com.taskmaster.ai.dto.AiStatusResponse;
import com.taskmaster.ai.provider.NoOpContentGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AiSuggestionService {

    private final AiProperties properties;
    private final AiContentGenerator activeGenerator;
    private final NoOpContentGenerator fallbackGenerator;

    public AiSuggestionService(AiProperties properties,
                                @Qualifier("activeAiContentGenerator") AiContentGenerator activeGenerator,
                                NoOpContentGenerator fallbackGenerator) {
        this.properties = properties;
        this.activeGenerator = activeGenerator;
        this.fallbackGenerator = fallbackGenerator;
    }

    public AiGenerationResult suggestDescription(AiGenerationRequest request) {
        try {
            return activeGenerator.generateDescription(request).join();
        } catch (RuntimeException ex) {
            log.warn("AI provider '{}' failed ({}); falling back to templated description",
                    activeGenerator.getProviderName(), ex.getMessage());
            return fallbackGenerator.generateDescription(request).join();
        }
    }

    public AiStatusResponse status() {
        return new AiStatusResponse(properties.isEnabled(), activeGenerator.getProviderName());
    }
}
