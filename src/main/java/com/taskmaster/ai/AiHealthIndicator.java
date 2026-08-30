package com.taskmaster.ai;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Reports AI feature configuration state under /actuator/health. Deliberately does not make a
 * live call to the provider on every health check (that would add latency/cost to a
 * frequently-polled endpoint) — it verifies the active provider is properly configured instead.
 */
@Component
@RequiredArgsConstructor
public class AiHealthIndicator implements HealthIndicator {

    private final AiProperties properties;

    @Override
    public Health health() {
        if (!properties.isEnabled()) {
            return Health.up().withDetail("provider", "disabled").build();
        }
        if ("openai".equalsIgnoreCase(properties.getProvider())
                && (properties.getOpenai().getApiKey() == null || properties.getOpenai().getApiKey().isBlank())) {
            return Health.down()
                    .withDetail("provider", "openai")
                    .withDetail("reason", "OPENAI_API_KEY is not configured")
                    .build();
        }
        return Health.up().withDetail("provider", properties.getProvider()).build();
    }
}
