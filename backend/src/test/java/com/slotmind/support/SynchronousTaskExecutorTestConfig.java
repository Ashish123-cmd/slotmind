package com.slotmind.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;

/**
 * AC-FND-06: the agentic loop's {@code TaskExecutor} is an injected bean, so tests can swap the
 * asynchronous pool for a synchronous one. Everything downstream of P-22 stays deterministic,
 * and only the two tests that deliberately assert asynchrony (AC-AGT-01, AC-AGT-12) see real threads.
 */
@TestConfiguration(proxyBeanMethods = false)
public class SynchronousTaskExecutorTestConfig {

    public static final String RESCHEDULE_TASK_EXECUTOR = "rescheduleTaskExecutor";

    @Bean(name = RESCHEDULE_TASK_EXECUTOR)
    @Primary
    public TaskExecutor rescheduleTaskExecutor() {
        return new SyncTaskExecutor();
    }
}
