package com.slotmind.agent;

import com.slotmind.support.AgentLoopTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.TaskExecutor;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-26 — AC-AGT-01: the endpoint does not wait for the loop.
 *
 * <p>Asserting "the count is still 0 after the PATCH" against the production pool is a race that passes
 * on a fast laptop and fails on a loaded CI box. The executor here is a real background pool with a gate
 * that is closed until the test opens it: the request provably returned while the fan-out was still
 * queued, and then Awaitility (never {@code Thread.sleep}) waits for the two suggestions to land.
 *
 * <p>This class deliberately does <em>not</em> import {@code SynchronousTaskExecutorTestConfig} — it is
 * the one place that wants asynchrony.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AgentAsynchronyTest.GatedAsyncExecutorConfig.class)
@DisplayName("AC-AGT-01 the loop never runs on the request thread")
class AgentAsynchronyTest extends AgentLoopTestSupport {

    @Test
    @DisplayName("AC-AGT-01 PATCH returns in under 250 ms, before any suggestion exists")
    void patchReturnsBeforeSuggestionsExist() throws Exception {
        // Warm up the request and write paths so the measurement is about this endpoint, not about the
        // JVM's first UPDATE or class loading. BUSY triggers nothing (D-10), so it changes no expectation.
        mvc.perform(get("/providers")).andExpect(status().isOk());
        patchProviderStatus("PRV-004", "BUSY");
        assertThat(suggestionCount()).isZero();

        long startedAt = System.nanoTime();
        patchProviderStatus("PRV-001", "OFFLINE");
        long elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000;

        assertThat(elapsedMillis)
                .as("PATCH must not wait for the fan-out")
                .isLessThan(250);
        assertThat(suggestionCount())
                .as("the fan-out is still gated, so the request cannot have waited for it")
                .isZero();

        GatedAsyncExecutorConfig.openGate();

        await().atMost(Duration.ofSeconds(2))
                .untilAsserted(() -> assertThat(suggestionCount()).isEqualTo(2));
        assertThat(appointmentStatus("APT-001")).isEqualTo("RESCHEDULE_PENDING");
        assertThat(appointmentStatus("APT-002")).isEqualTo("RESCHEDULE_PENDING");
    }

    /** A real thread pool whose worker waits for {@link #openGate()} — determinism without a fake. */
    @TestConfiguration(proxyBeanMethods = false)
    static class GatedAsyncExecutorConfig {

        private static final CountDownLatch GATE = new CountDownLatch(1);

        static void openGate() {
            GATE.countDown();
        }

        @Bean
        @Primary
        public TaskExecutor gatedRescheduleTaskExecutor() {
            ExecutorService pool = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "slotmind-agent-gated");
                thread.setDaemon(true);
                return thread;
            });
            return task -> pool.execute(() -> {
                try {
                    GATE.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                task.run();
            });
        }
    }
}
