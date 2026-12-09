package com.slotmind.agent;

import com.slotmind.support.AgentLoopTestSupport;
import com.slotmind.support.SynchronousTaskExecutorTestConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-24 — AC-AGT-06: the slot-cancelled trigger goes through the <em>same</em> pipeline as the offline one.
 *
 * <p>The evidence that it is one loop and not two is structural: both listeners end in the same
 * {@code RescheduleAgent#handle}, and both produce a normal {@code PENDING} suggestion whose
 * {@code triggerReason} is the only difference. This test pins the observable half of that claim — one
 * suggestion for the booked slot, none for the empty one.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(SynchronousTaskExecutorTestConfig.class)
@DisplayName("AC-AGT-06 slot cancellation feeds the shared pipeline")
class SlotCancelledTriggerTest extends AgentLoopTestSupport {

    @Test
    @DisplayName("AC-AGT-06 cancelling a booked slot suggests a new home for its appointment")
    void cancellingABookedSlotCreatesOneSuggestion() throws Exception {
        // SLT-001 holds APT-001 (Dr. Chen, GENERAL); SLT-005 is the clinic's only open GENERAL slot.
        patchSlotStatus("SLT-001", "CANCELLED");

        assertThat(suggestions()).containsExactly("APT-001|SLOT_CANCELLED|PENDING|SLT-005");
        assertThat(appointmentStatus("APT-001")).isEqualTo("RESCHEDULE_PENDING");
        assertThat(slotStatus("SLT-001")).isEqualTo("CANCELLED");
        assertThat(appointmentSlot("APT-001")).isEqualTo("SLT-001");
    }

    @Test
    @DisplayName("AC-AGT-06 cancelling an unbooked slot suggests nothing")
    void cancellingAnOpenSlotCreatesNothing() throws Exception {
        patchSlotStatus("SLT-005", "CANCELLED");

        assertThat(suggestionCount()).isZero();
        assertThat(appointmentStatus("APT-001")).isEqualTo("CONFIRMED");
    }

    @Test
    @DisplayName("AC-AGT-14 cancelling an unknown slot returns 404 and triggers nothing")
    void unknownSlotDoesNotTriggerTheLoop() throws Exception {
        mvc.perform(patch("/slots/SLT-999/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SLOT_NOT_FOUND"));

        assertThat(suggestionCount()).isZero();
        assertThat(appointmentStatus("APT-001")).isEqualTo("CONFIRMED");
    }
}
