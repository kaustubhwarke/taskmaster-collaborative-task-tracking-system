package com.taskmaster.ai.provider;

import com.taskmaster.ai.AiContentGenerator;
import com.taskmaster.ai.AiProperties;
import com.taskmaster.ai.dto.AiGenerationRequest;
import com.taskmaster.ai.dto.AiGenerationResult;
import com.taskmaster.common.config.AsyncConfig;
import java.net.http.HttpClient;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Adapts the OpenAI chat completions API to {@link AiContentGenerator}. Only instantiated when
 * {@code taskmaster.ai.provider=openai} (see {@code AiConfig}); the HTTP call runs on the
 * dedicated {@code aiProviderExecutor} with a hard timeout so a slow/unreachable provider never
 * blocks a task create/update request — {@code AiSuggestionService} falls back to
 * {@link NoOpContentGenerator} on timeout or error.
 */
@Slf4j
@Component
public class OpenAiContentGenerator implements AiContentGenerator {

    public static final String NAME = "openai";

    private final AiProperties properties;
    private final Executor aiProviderExecutor;
    private final RestClient restClient;

    public OpenAiContentGenerator(AiProperties properties,
                                   @Qualifier(AsyncConfig.AI_PROVIDER_EXECUTOR) Executor aiProviderExecutor) {
        this.properties = properties;
        this.aiProviderExecutor = aiProviderExecutor;
        // Force HTTP/1.1: the JDK HttpClient's default HTTP/2-with-h2c-upgrade negotiation over
        // plain http:// trips up simple test doubles (e.g. WireMock) with stream-reset errors,
        // and OpenAI's API itself is served over HTTP/1.1-compatible infra either way.
        HttpClient jdkHttpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
        this.restClient = RestClient.builder()
                .baseUrl(properties.getOpenai().getBaseUrl())
                .requestFactory(new JdkClientHttpRequestFactory(jdkHttpClient))
                .build();
    }

    @Override
    public String getProviderName() {
        return NAME;
    }

    @Override
    public CompletableFuture<AiGenerationResult> generateDescription(AiGenerationRequest request) {
        return CompletableFuture.supplyAsync(() -> callOpenAi(request), aiProviderExecutor)
                .orTimeout(properties.getOpenai().getTimeoutMs(), java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    private AiGenerationResult callOpenAi(AiGenerationRequest request) {
        String prompt = "Write a concise, actionable task description for a task titled '"
                + request.title() + "'." + (request.hints() == null || request.hints().isBlank()
                ? "" : " Additional context: " + request.hints());

        Map<String, Object> body = Map.of(
                "model", properties.getOpenai().getModel(),
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "max_tokens", 200);

        ChatCompletionResponse response = restClient.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + properties.getOpenai().getApiKey())
                .body(body)
                .retrieve()
                .body(ChatCompletionResponse.class);

        String text = (response == null || response.choices() == null || response.choices().isEmpty())
                ? ""
                : response.choices().get(0).message().content();
        return new AiGenerationResult(text.trim(), NAME, Instant.now());
    }

    private record ChatCompletionResponse(List<Choice> choices) {
    }

    private record Choice(ChatMessage message) {
    }

    private record ChatMessage(String content) {
    }
}
