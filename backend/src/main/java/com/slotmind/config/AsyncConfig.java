package com.slotmind.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * AC-FND-06 / AC-AGT-01 — the agentic loop never runs on the request thread.
 *
 * <p>The executor is a named bean, not an ad-hoc {@code new Thread}: tests replace it by name with a
 * deterministic one ({@code SynchronousTaskExecutorTestConfig}), and the endpoint's latency then has
 * nothing to do with how long re-scheduling takes. The pool is deliberately small — this is a clinic
 * desk, not a batch cluster — and bounded queueing keeps a burst of offline clicks from spawning threads
 * without limit.
 *
 * <p>{@code waitForTasksToCompleteOnShutdown} is not decoration: an accepted suggestion that never lands
 * because the JVM stopped mid-fan-out would be a silent data loss the desk cannot see.
 */
@Configuration(proxyBeanMethods = false)
public class AsyncConfig {

    public static final String RESCHEDULE_TASK_EXECUTOR = "rescheduleTaskExecutor";

    @Bean(name = RESCHEDULE_TASK_EXECUTOR)
    public ThreadPoolTaskExecutor rescheduleTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("slotmind-agent-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(5);
        return executor;
    }
}
