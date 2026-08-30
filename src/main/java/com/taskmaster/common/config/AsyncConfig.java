package com.taskmaster.common.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.jvm.ExecutorServiceMetrics;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Named, independently-sized executors per workload (never one shared pool) — see
 * IMPLEMENTATION_PLAN.md / LLD.md for sizing rationale. All are I/O-bound workloads, so pools are
 * sized well above core count with a bounded queue so the app fails predictably (CallerRuns
 * back-pressure) rather than OOMing under a burst. Each is registered with Micrometer so
 * active-thread/queue-size/completed-task gauges show up under /actuator/prometheus.
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class AsyncConfig implements AsyncConfigurer {

    public static final String NOTIFICATION_EXECUTOR = "notificationExecutor";
    public static final String AI_PROVIDER_EXECUTOR = "aiProviderExecutor";
    public static final String ATTACHMENT_EXECUTOR = "attachmentExecutor";

    private final MeterRegistry meterRegistry;

    @Bean(NOTIFICATION_EXECUTOR)
    public Executor notificationExecutor() {
        return build(NOTIFICATION_EXECUTOR, "notif-", 4, 16, 500, new ThreadPoolExecutor.CallerRunsPolicy());
    }

    @Bean(AI_PROVIDER_EXECUTOR)
    public Executor aiProviderExecutor() {
        return build(AI_PROVIDER_EXECUTOR, "ai-", 2, 5, 50, new ThreadPoolExecutor.AbortPolicy());
    }

    @Bean(ATTACHMENT_EXECUTOR)
    public Executor attachmentExecutor() {
        return build(ATTACHMENT_EXECUTOR, "attach-", 2, 8, 200, new ThreadPoolExecutor.CallerRunsPolicy());
    }

    @Override
    public Executor getAsyncExecutor() {
        return notificationExecutor();
    }

    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return (throwable, method, params) ->
                log.error("Unhandled exception in @Async method {}: {}", method, throwable.getMessage(), throwable);
    }

    private ThreadPoolTaskExecutor build(String metricName, String prefix, int core, int max, int queueCapacity,
                                          java.util.concurrent.RejectedExecutionHandler rejectionPolicy) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix(prefix);
        executor.setCorePoolSize(core);
        executor.setMaxPoolSize(max);
        executor.setQueueCapacity(queueCapacity);
        executor.setRejectedExecutionHandler(rejectionPolicy);
        executor.setTaskDecorator(new MdcTaskDecorator());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);
        executor.initialize();
        ExecutorServiceMetrics.monitor(meterRegistry, executor.getThreadPoolExecutor(), metricName);
        return executor;
    }
}
