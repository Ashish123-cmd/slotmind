package com.slotmind.agent;

import com.slotmind.support.AgentLoopTestSupport;
import com.slotmind.support.SynchronousTaskExecutorTestConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * P-25 — AC-AGT-07/08: a trigger is a state change, not a request for another row.
 *
 * <p>The dedupe is deliberately one repository query
 * ({@code existsByAppointmentIdAndTriggerReasonAndStatus}) rather than an in-memory filter over the
 * appointment's suggestions: the check has to hold while other threads write, and a query is the only
 * version of it the database can answer consistently.
 *
 * <p>The second test is the interesting one — two <em>different</em> reasons are allowed to coexist, so
 * the desk sees that a patient lost their clinician <em>and</em> their slot. Collapsing them would hide
 * half the story.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(SynchronousTaskExecutorTestConfig.class)
@DisplayName("AC-AGT-07/08 dedupe per trigger reason")
class TriggerDedupeTest extends AgentLoopTestSupport {

    @Test
    @DisplayName("AC-AGT-07 a repeated offline trigger does not duplicate pending suggestions")
    void repeatedOfflineDoesNotDuplicate() throws Exception {
        patchProviderStatus("PRV-001", "OFFLINE");
        assertThat(suggestionCount()).isEqualTo(2);

        // The demo must be replayable: the clinician comes back, then goes offline again.
        patchProviderStatus("PRV-001", "AVAILABLE");
        patchProviderStatus("PRV-001", "OFFLINE");

        assertThat(suggestionCount()).isEqualTo(2);
        assertThat(suggestions()).containsExactly(
                "APT-001|PROVIDER_OFFLINE|PENDING|SLT-005",
                "APT-002|PROVIDER_OFFLINE|PENDING|SLT-005");
    }

    @Test
    @DisplayName("AC-AGT-08 a different reason may add a second pending suggestion")
    void differentReasonsCoexist() throws Exception {
        patchProviderStatus("PRV-001", "OFFLINE");
        assertThat(reasonsFor("APT-001")).containsExactly("PROVIDER_OFFLINE");

        // APT-001 is still sitting on SLT-001; the slot now dies underneath it as well.
        patchSlotStatus("SLT-001", "CANCELLED");

        assertThat(reasonsFor("APT-001"))
                .containsExactly("PROVIDER_OFFLINE", "SLOT_CANCELLED");
        assertThat(jdbc.queryForObject(
                "select count(*) from reschedule_suggestions where appointment_id = 'APT-001' and status = 'PENDING'",
                Integer.class)).isEqualTo(2);
    }

    private List<String> reasonsFor(String appointmentId) {
        return jdbc.query("""
                        select trigger_reason from reschedule_suggestions
                         where appointment_id = ?
                         order by id
                        """,
                (rs, rowNum) -> rs.getString("trigger_reason"), appointmentId);
    }
}
