package com.taskmaster.common.config;

import com.taskmaster.common.web.CorrelationIdFilter;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

/**
 * MDC is thread-local, so the correlation id set by {@link CorrelationIdFilter} on the request
 * thread would otherwise vanish the moment work hops onto an {@code @Async} executor thread.
 * This decorator captures the caller's MDC context and restores it inside the worker thread.
 */
public class MdcTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        Map<String, String> contextMap = MDC.getCopyOfContextMap();
        return () -> {
            try {
                if (contextMap != null) {
                    MDC.setContextMap(contextMap);
                }
                runnable.run();
            } finally {
                MDC.clear();
            }
        };
    }
}
