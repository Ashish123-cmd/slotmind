package com.slotmind.scheduling.ai.prompt;

import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.domain.model.Specialty;
import com.slotmind.domain.model.TriggerReason;
import com.slotmind.scheduling.RescheduleRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AC-AI-01/02 scheduling prompts")
class PromptBuilderTest {

    private final Provider currentProvider = new Provider("PRV-001", "Dr. Chen",
            Specialty.GENERAL, ProviderStatus.OFFLINE);
    private final Provider alternateProvider = new Provider("PRV-004", "Dr. Verma",
            Specialty.GENERAL, ProviderStatus.BUSY);
    private final Slot currentSlot = new Slot("SLT-001", currentProvider,
            LocalDateTime.of(2026, 12, 9, 9, 0), 30, SlotStatus.BOOKED);
    private final Slot candidateSlot = new Slot("SLT-005", alternateProvider,
            LocalDateTime.of(2026, 12, 9, 11, 30), 30, SlotStatus.OPEN);

    @Test
    @DisplayName("AC-AI-01/02 offline prompt snapshot contains the alternate-clinician instruction")
    void offlinePromptSnapshot() {
        String prompt = new OfflinePrompt().build(new RescheduleRequest("APT-001", "Nina Alvarez",
                AppointmentType.URGENT, 30, currentProvider, currentSlot, TriggerReason.PROVIDER_OFFLINE,
                List.of(candidateSlot), List.of(currentProvider, alternateProvider)));

        assertThat(prompt).isEqualTo("""
                You help a clinic coordinator find a patient-friendly rebooking option.
                Patient: Nina Alvarez
                Appointment type and urgency: URGENT
                Appointment duration: 30 minutes
                Current appointment: 2026-12-09T09:00:00 with Dr. Chen
                Trigger reason: PROVIDER_OFFLINE
                Candidate slots:
                - SLT-005 | 2026-12-09T11:30:00 | 30 minutes | PRV-004 | Dr. Verma | specialty GENERAL | status BUSY
                Provider roster:
                - PRV-001 | Dr. Chen | specialty GENERAL | status OFFLINE
                - PRV-004 | Dr. Verma | specialty GENERAL | status BUSY
                Instruction: The current clinician is unavailable. An alternate clinician of the same specialty is acceptable when the original clinician has no suitable candidate slot.
                Return one JSON object with slotId, alternateProviderId (or null), confidence from 0 to 1, and patient-friendly reasoning. Do not put ids or internal status names in reasoning.""");
    }

    @Test
    @DisplayName("AC-AI-01/02 cancelled prompt snapshot prefers the same clinician")
    void cancelledPromptSnapshot() {
        String prompt = new SlotCancelledPrompt().build(new RescheduleRequest("APT-001", "Nina Alvarez",
                AppointmentType.URGENT, 30, currentProvider, currentSlot, TriggerReason.SLOT_CANCELLED,
                List.of(candidateSlot), List.of(currentProvider, alternateProvider)));

        assertThat(prompt).contains("Trigger reason: SLOT_CANCELLED")
                .contains("Keep the same clinician when possible")
                .contains("2026-12-09T11:30:00")
                .contains("Appointment type and urgency: URGENT")
                .contains("Dr. Verma | specialty GENERAL | status BUSY");
        assertThat(prompt).isNotEqualTo(new OfflinePrompt().build(new RescheduleRequest("APT-001",
                "Nina Alvarez", AppointmentType.URGENT, 30, currentProvider, currentSlot,
                TriggerReason.SLOT_CANCELLED, List.of(candidateSlot),
                List.of(currentProvider, alternateProvider))));
    }
}
