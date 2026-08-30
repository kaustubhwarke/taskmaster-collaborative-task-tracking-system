package com.taskmaster.ai.provider;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.taskmaster.ai.AiProperties;
import com.taskmaster.ai.dto.AiGenerationRequest;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Contract test against a WireMock stub — never calls the real OpenAI API. Verifies request/
 * response mapping only; timeout/fallback behavior is covered by AiSuggestionServiceTest.
 */
class OpenAiContentGeneratorTest {

    private WireMockServer wireMockServer;
    private OpenAiContentGenerator generator;

    @BeforeEach
    void setUp() {
        wireMockServer = new WireMockServer(0);
        wireMockServer.start();

        AiProperties properties = new AiProperties();
        properties.getOpenai().setBaseUrl(wireMockServer.baseUrl());
        properties.getOpenai().setApiKey("test-key");
        properties.getOpenai().setModel("gpt-4o-mini");
        properties.getOpenai().setTimeoutMs(5000);

        generator = new OpenAiContentGenerator(properties, Executors.newSingleThreadExecutor());
    }

    @AfterEach
    void tearDown() {
        wireMockServer.stop();
    }

    @Test
    void generatesDescriptionFromChatCompletionResponse() {
        wireMockServer.stubFor(post(urlEqualTo("/chat/completions"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "choices": [
                                    { "message": { "content": "Implement the login form." } }
                                  ]
                                }
                                """)));

        var result = generator.generateDescription(new AiGenerationRequest("Login form", "Use OAuth")).join();

        assertThat(result.generatedText()).isEqualTo("Implement the login form.");
        assertThat(result.providerName()).isEqualTo("openai");
    }

    @Test
    void generatesDescription_withEmptyChoicesArray_returnsEmptyTextInsteadOfThrowing() {
        wireMockServer.stubFor(post(urlEqualTo("/chat/completions"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"choices\": []}")));

        var result = generator.generateDescription(new AiGenerationRequest("Anything", null)).join();

        assertThat(result.generatedText()).isEmpty();
        assertThat(result.providerName()).isEqualTo("openai");
    }

    @Test
    void getProviderName_isOpenAi() {
        assertThat(generator.getProviderName()).isEqualTo("openai");
    }

    @Test
    void generatesDescription_withBlankHints_omitsAdditionalContextFromPrompt() {
        wireMockServer.stubFor(post(urlEqualTo("/chat/completions"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "choices": [
                                    { "message": { "content": "Implement the dashboard." } }
                                  ]
                                }
                                """)));

        var result = generator.generateDescription(new AiGenerationRequest("Dashboard", "")).join();

        assertThat(result.generatedText()).isEqualTo("Implement the dashboard.");
        wireMockServer.verify(com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor(urlEqualTo("/chat/completions"))
                .withRequestBody(com.github.tomakehurst.wiremock.client.WireMock.notMatching(".*Additional context.*")));
    }
}
