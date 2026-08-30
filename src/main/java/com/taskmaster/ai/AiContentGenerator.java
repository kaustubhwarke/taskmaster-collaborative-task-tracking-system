package com.taskmaster.ai;

import com.taskmaster.ai.dto.AiGenerationRequest;
import com.taskmaster.ai.dto.AiGenerationResult;
import java.util.concurrent.CompletableFuture;

/**
 * Strategy interface for task-description generation. {@code AiConfig} selects the active
 * implementation from {@code taskmaster.ai.provider}, so adding a new provider (Anthropic,
 * Azure OpenAI, ...) never touches the calling code in {@code AiSuggestionService}.
 */
public interface AiContentGenerator {

    String getProviderName();

    CompletableFuture<AiGenerationResult> generateDescription(AiGenerationRequest request);
}
