package com.taskmaster.security.ratelimit;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "taskmaster.security.rate-limit")
public class RateLimitProperties {

    private Rule login = new Rule(5, 5);
    private Rule register = new Rule(5, 5);

    @Getter
    @Setter
    public static class Rule {
        private int capacity;
        private int refillPerMinute;

        public Rule(int capacity, int refillPerMinute) {
            this.capacity = capacity;
            this.refillPerMinute = refillPerMinute;
        }
    }
}
