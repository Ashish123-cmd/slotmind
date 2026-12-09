package com.slotmind.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.TaskExecutor;

/**
 * AC-FND-06: the agentic loop's {@code TaskExecutor} is an injected bean, so tests replace the pool with a
 * deterministic one instead of racing the production threads.
 *
 * <p><strong>Why not {@code SyncTaskExecutor}?</strong> Running the fan-out inline would begin a *new*
 * transaction inside the committing thread's {@code AFTER_COMMIT} callback — the old
 * transaction's {@code EntityManager} and synchronisations are still bound there, so the inner commit
 * would clear state the outer commit is about to use. This executor hands the work to a fresh thread and
 * waits for it: the caller only continues once every suggestion exists (deterministic assertions), the
 * work still runs after the outer commit (AC-AGT-11 holds), and no nested transaction is ever started on
 * the committing thread. Only {@code AgentAsynchronyTest} deliberately replaces this with a gated pool
 * (AC-AGT-01).
 */
@TestConfiguration(proxyBeanMethods = false)
public class SynchronousTaskExecutorTestConfig {

    @Bean
    @Primary
    public TaskExecutor deterministicRescheduleTaskExecutor() {
        return task -> {
            Thread worker = new Thread(task, "slotmind-agent-test");
            worker.setDaemon(true);
            worker.start();
            try {
                worker.join();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("interrupted while waiting for the agent fan-out", ex);
            }
        };
    }
}

