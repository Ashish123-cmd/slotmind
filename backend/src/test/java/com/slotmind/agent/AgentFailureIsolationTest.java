package com.slotmind.agent;

import com.slotmind.domain.model.TriggerReason;
import com.slotmind.service.SuggestService;
import com.slotmind.support.AgentLoopTestSupport;
import com.slotmind.support.SynchronousTaskExecutorTestConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * P-27 — AC-AGT-12: one bad patient cannot take the batch down with them.
 *
 * <p>A spy on {@link SuggestService} is the honest way to inject the failure: the loop is untouched, only
 * one appointment's processing blows up, and the HTTP response must still be a 200. A fake strategy would
 * have proven less — it would fail for every appointment and hide the isolation.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(SynchronousTaskExecutorTestConfig.class)
@DisplayName("AC-AGT-12 per-appointment failure isolation")
class AgentFailureIsolationTest extends AgentLoopTestSupport {

    @MockitoSpyBean
    private SuggestService suggestService;

    @Test
    @DisplayName("AC-AGT-12 a failing appointment is logged and the rest of the batch still runs")
    void oneFailingAppointmentDoesNotAbortTheBatch() throws Exception {
        doThrow(new IllegalStateException("strategy blew up for APT-001"))
                .when(suggestService).suggestForTrigger(eq("APT-001"), any());
        doCallRealMethod().when(suggestService).suggestForTrigger(eq("APT-002"), any());

        patchProviderStatus("PRV-001", "OFFLINE");

        // The HTTP call is unaffected, APT-002 got its proposal, and APT-001's failed transaction left
        // no half-written state behind.
        assertThat(suggestions()).containsExactly("APT-002|PROVIDER_OFFLINE|PENDING|SLT-005");
        assertThat(appointmentStatus("APT-001")).isEqualTo("CONFIRMED");
        assertThat(appointmentStatus("APT-002")).isEqualTo("RESCHEDULE_PENDING");
        verify(suggestService).suggestForTrigger("APT-001", TriggerReason.PROVIDER_OFFLINE);
    }
}
