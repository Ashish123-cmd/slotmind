package com.slotmind.agent;

import com.slotmind.domain.model.TriggerReason;
import com.slotmind.service.SuggestService;
import com.slotmind.support.AgentLoopTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-26 — AC-AGT-01: the endpoint does not wait for the loop.
 *
 * <p>The production executor is used, but the service call is held behind a latch. That makes the
 * asynchrony assertion deterministic without replacing the executor: the request provably returns while
 * the worker is blocked, and then Awaitility (never {@code Thread.sleep}) waits for both suggestions.
 *
 * <p>This class deliberately does <em>not</em> import {@code SynchronousTaskExecutorTestConfig} — it is
 * the one place that exercises the production executor.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("AC-AGT-01 the loop never runs on the request thread")
class AgentAsynchronyTest extends AgentLoopTestSupport {

    private final CountDownLatch suggestionStarted = new CountDownLatch(1);
    private final CountDownLatch allowSuggestion = new CountDownLatch(1);

    @MockitoSpyBean
    private SuggestService suggestService;

    @Test
    @DisplayName("AC-AGT-01 PATCH returns in under 250 ms, before any suggestion exists")
    void patchReturnsBeforeSuggestionsExist() throws Exception {
        // Warm up the request and write paths so the measurement is about this endpoint, not about the
        // JVM's first UPDATE or class loading. BUSY triggers nothing (D-10), so it changes no expectation.
        mvc.perform(get("/providers")).andExpect(status().isOk());
        patchProviderStatus("PRV-004", "BUSY");
        assertThat(suggestionCount()).isZero();

        doAnswer(invocation -> {
            suggestionStarted.countDown();
            if (!allowSuggestion.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("test did not release the suggestion worker");
            }
            return invocation.callRealMethod();
        }).when(suggestService).suggestForTrigger(any(String.class), any(TriggerReason.class));

        try {
            long startedAt = System.nanoTime();
            patchProviderStatus("PRV-001", "OFFLINE");
            long elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000;

            assertThat(elapsedMillis)
                    .as("PATCH must not wait for the fan-out")
                    .isLessThan(250);
            assertThat(suggestionCount())
                    .as("the suggestion call is still gated, so the request cannot have waited for it")
                    .isZero();
            assertThat(suggestionStarted.await(1, TimeUnit.SECONDS))
                    .as("the production executor must start processing on a worker")
                    .isTrue();
        } finally {
            allowSuggestion.countDown();
        }

        await().atMost(Duration.ofSeconds(2))
                .untilAsserted(() -> assertThat(suggestionCount()).isEqualTo(2));
        assertThat(appointmentStatus("APT-001")).isEqualTo("RESCHEDULE_PENDING");
        assertThat(appointmentStatus("APT-002")).isEqualTo("RESCHEDULE_PENDING");
    }
}
