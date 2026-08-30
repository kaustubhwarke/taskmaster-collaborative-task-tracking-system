package com.taskmaster.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.taskmaster.ai.provider.NoOpContentGenerator;
import com.taskmaster.ai.provider.OpenAiContentGenerator;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

class AiConfigTest {

    private final NoOpContentGenerator noOp = new NoOpContentGenerator();
    private final OpenAiContentGenerator openAi =
            new OpenAiContentGenerator(new AiProperties(), Executors.newSingleThreadExecutor());

    @Test
    void whenDisabled_selectsNoOpRegardlessOfProvider() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(false);
        properties.setProvider("openai");

        AiConfig config = new AiConfig(properties, noOp, openAi);

        assertThat(config.activeAiContentGenerator()).isSameAs(noOp);
    }

    @Test
    void whenProviderIsOpenAi_selectsOpenAiGenerator() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        properties.setProvider("openai");

        AiConfig config = new AiConfig(properties, noOp, openAi);

        assertThat(config.activeAiContentGenerator()).isSameAs(openAi);
    }

    @Test
    void whenProviderIsUnknown_fallsBackToNoOp() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        properties.setProvider("something-else");

        AiConfig config = new AiConfig(properties, noOp, openAi);

        assertThat(config.activeAiContentGenerator()).isSameAs(noOp);
    }

    @Test
    void providerNameIsCaseInsensitive() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        properties.setProvider("OpenAI");

        AiConfig config = new AiConfig(properties, noOp, openAi);

        assertThat(config.activeAiContentGenerator()).isSameAs(openAi);
    }
}
