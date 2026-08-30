package com.taskmaster.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Status;

class AiHealthIndicatorTest {

    @Test
    void whenDisabled_reportsUp() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(false);

        var health = new AiHealthIndicator(properties).health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("provider", "disabled");
    }

    @Test
    void whenOpenAiWithoutApiKey_reportsDown() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        properties.setProvider("openai");
        properties.getOpenai().setApiKey("");

        var health = new AiHealthIndicator(properties).health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    }

    @Test
    void whenOpenAiWithApiKey_reportsUp() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        properties.setProvider("openai");
        properties.getOpenai().setApiKey("sk-test");

        var health = new AiHealthIndicator(properties).health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
    }

    @Test
    void whenNoopProvider_reportsUp() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        properties.setProvider("noop");

        var health = new AiHealthIndicator(properties).health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("provider", "noop");
    }
}
