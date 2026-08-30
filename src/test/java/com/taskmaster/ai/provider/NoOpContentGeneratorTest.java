package com.taskmaster.ai.provider;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskmaster.ai.dto.AiGenerationRequest;
import org.junit.jupiter.api.Test;

class NoOpContentGeneratorTest {

    private final NoOpContentGenerator generator = new NoOpContentGenerator();

    @Test
    void getProviderName_isNoop() {
        assertThat(generator.getProviderName()).isEqualTo("noop");
    }

    @Test
    void generateDescription_includesTitleAndHints() {
        var result = generator.generateDescription(new AiGenerationRequest("Fix the bug", "prod incident")).join();

        assertThat(result.generatedText()).contains("Fix the bug").contains("prod incident");
        assertThat(result.providerName()).isEqualTo("noop");
        assertThat(result.generatedAt()).isNotNull();
    }

    @Test
    void generateDescription_withBlankTitleAndHints_fallsBackToGenericWording() {
        var result = generator.generateDescription(new AiGenerationRequest("", "")).join();

        assertThat(result.generatedText()).contains("this task");
        assertThat(result.generatedText()).doesNotContain("Additional context");
    }

    @Test
    void generateDescription_withNullTitleAndHints_fallsBackToGenericWording() {
        var result = generator.generateDescription(new AiGenerationRequest(null, null)).join();

        assertThat(result.generatedText()).contains("this task");
    }
}
