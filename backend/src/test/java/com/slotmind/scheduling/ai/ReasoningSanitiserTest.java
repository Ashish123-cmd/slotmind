package com.slotmind.scheduling.ai;

import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.domain.model.Specialty;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AC-AI-09 patient-friendly reasoning")
class ReasoningSanitiserTest {

    @Test
    @DisplayName("AC-AI-09 identifiers and internal status names are removed and text length is bounded")
    void sanitisesInternalDetails() {
        Provider provider = new Provider("PRV-004", "Dr. Verma", Specialty.GENERAL, ProviderStatus.BUSY);
        Slot slot = new Slot("SLT-005", provider, LocalDateTime.of(2026, 12, 9, 11, 30),
                30, SlotStatus.OPEN);
        ReasoningSanitiser sanitiser = new ReasoningSanitiser();

        String result = sanitiser.sanitise(
                "APT-001 can move because PROVIDER_OFFLINE; Dr. Verma has a time available for the patient.",
                slot);
        String longReason = sanitiser.sanitise("A".repeat(500), slot);

        assertThat(result).hasSizeBetween(40, 400)
                .doesNotContain("APT-001", "PROVIDER_OFFLINE", "RESCHEDULE_PENDING");
        assertThat(longReason).hasSize(400);
    }
}
