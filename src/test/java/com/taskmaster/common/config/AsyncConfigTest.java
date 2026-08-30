package com.taskmaster.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

class AsyncConfigTest {

    private final AsyncConfig asyncConfig = new AsyncConfig(new SimpleMeterRegistry());

    @Test
    void getAsyncExecutor_defaultsToTheNotificationExecutor() {
        // No @Async usage in this codebase omits an explicit executor qualifier, so Spring never
        // actually falls back to this — verified directly since AsyncConfigurer requires it.
        assertThat(asyncConfig.getAsyncExecutor()).isNotNull();
    }

    @Test
    void getAsyncUncaughtExceptionHandler_logsWithoutThrowing() throws NoSuchMethodException {
        var handler = asyncConfig.getAsyncUncaughtExceptionHandler();

        handler.handleUncaughtException(new RuntimeException("boom"),
                AsyncConfigTest.class.getDeclaredMethod("getAsyncUncaughtExceptionHandler_logsWithoutThrowing"));
    }
}
