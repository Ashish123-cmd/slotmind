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
 * P-22 — AC-AGT-02/03/04/05/10/14: the synchronous skeleton of the loop, before any of the async
 * plumbing is allowed to matter.
 *
 * <p>Deliberately <em>not</em> {@code @Transactional}: the listener is {@code AFTER_COMMIT}, so the test
 * transaction would hide the very thing under test. {@link AgentLoopTestSupport} restores Addendum A
 * instead, which is also why these assertions can talk about the real {@code PRV-001} demo tip
 * (APT-001 + APT-002 contending for {@code SLT-005}) rather than a fixture clinic.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(SynchronousTaskExecutorTestConfig.class)
@DisplayName("AC-AGT-02…05/10/14 offline trigger fans out to confirmed appointments")
class RescheduleAgentOfflineTriggerTest extends AgentLoopTestSupport {

    @Test
    @DisplayName("AC-AGT-02/03/04 going offline suggests a slot for each confirmed appointment only")
    void providerOfflineFansOutToConfirmedAppointments() throws Exception {
        patchProviderStatus("PRV-001", "OFFLINE");

        // Both of Dr. Chen's confirmed patients, and only them: APT-003 (another clinician) and
        // APT-004 are untouched, which is what "only CONFIRMED appointments of that provider" means.
        assertThat(suggestions()).containsExactly(
                "APT-001|PROVIDER_OFFLINE|PENDING|SLT-005",
                "APT-002|PROVIDER_OFFLINE|PENDING|SLT-005");

        assertThat(appointmentStatus("APT-001")).isEqualTo("RESCHEDULE_PENDING");
        assertThat(appointmentStatus("APT-002")).isEqualTo("RESCHEDULE_PENDING");
        assertThat(appointmentStatus("APT-003")).isEqualTo("CONFIRMED");
        assertThat(appointmentStatus("APT-004")).isEqualTo("CONFIRMED");

        // A suggestion is a proposal, not a move: the patient keeps their slot until the desk accepts.
        assertThat(appointmentSlot("APT-001")).isEqualTo("SLT-001");
        assertThat(slotStatus("SLT-001")).isEqualTo("BOOKED");
        assertThat(slotStatus("SLT-005")).isEqualTo("OPEN");
        assertThat(providerStatus("PRV-001")).isEqualTo("OFFLINE");
    }

    @Test
    @DisplayName("AC-AGT-05 BUSY and AVAILABLE changes trigger nothing (D-10)")
    void normalStatusChangesDoNotTriggerTheLoop() throws Exception {
        patchProviderStatus("PRV-004", "BUSY");
        patchProviderStatus("PRV-002", "AVAILABLE");

        assertThat(suggestionCount()).isZero();
        assertThat(appointmentStatus("APT-001")).isEqualTo("CONFIRMED");
    }

    @Test
    @DisplayName("AC-AGT-14 an unknown provider is 404 and triggers nothing")
    void unknownProviderIsNotFoundAndTriggersNothing() throws Exception {
        mvc.perform(patch("/providers/PRV-999/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OFFLINE\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PROVIDER_NOT_FOUND"));

        assertThat(suggestionCount()).isZero();
        assertThat(appointmentStatus("APT-001")).isEqualTo("CONFIRMED");
    }

    @Test
    @DisplayName("AC-AGT-10 zero candidates escalates with a no-option card instead of silence")
    void noCandidateEscalatesInsteadOfFailing() throws Exception {
        // PRV-003 is the clinic's only PEDIATRIC clinician and APT-003 is URGENT, so the engine has
        // nothing to offer — the case the brief must never answer with an empty screen.
        patchProviderStatus("PRV-003", "OFFLINE");

        assertThat(suggestionCount()).isEqualTo(1);
        var card = jdbc.queryForMap("""
                select appointment_id, recommended_slot_id, confidence, reasoning, status, trigger_reason
                  from reschedule_suggestions
                """);
        assertThat(card.get("appointment_id")).isEqualTo("APT-003");
        assertThat(card.get("recommended_slot_id")).isNull();
        assertThat(((Number) card.get("confidence")).doubleValue()).isZero();
        assertThat(card.get("status")).isEqualTo("PENDING");
        assertThat(card.get("trigger_reason")).isEqualTo("PROVIDER_OFFLINE");
        assertThat((String) card.get("reasoning"))
                .containsIgnoringCase("call the patient")
                .doesNotContain("APT-", "PRV-", "SLT-", "PROVIDER_OFFLINE");

        assertThat(appointmentStatus("APT-003")).isEqualTo("RESCHEDULE_PENDING");
    }
}
