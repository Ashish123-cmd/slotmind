package com.slotmind.scheduling;

import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.domain.model.Specialty;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AC-ENG-05..07 candidate slot boundary")
class CandidateSlotsTest {

    @Test
    @DisplayName("AC-ENG-05..07 filters impossible slots and orders the rest deterministically")
    void filtersAndOrdersCandidates() {
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 12, 0);
        Provider own = new Provider("PRV-001", "Own", Specialty.GENERAL, ProviderStatus.AVAILABLE);
        Provider busy = new Provider("PRV-004", "Busy", Specialty.GENERAL, ProviderStatus.BUSY);
        Provider offline = new Provider("PRV-003", "Offline", Specialty.PEDIATRIC, ProviderStatus.OFFLINE);
        Slot ownCurrent = new Slot("SLT-001", own, now.plusHours(1), 30, SlotStatus.BOOKED);
        Appointment appointment = new Appointment("APT-001", "Patient", AppointmentType.ROUTINE,
                AppointmentStatus.CONFIRMED, own, ownCurrent, 30, now.minusDays(1));

        Slot later = new Slot("SLT-005", busy, now.plusHours(3), 30, SlotStatus.OPEN);
        Slot earlier = new Slot("SLT-004", busy, now.plusHours(2), 30, SlotStatus.OPEN);
        Slot tooShort = new Slot("SLT-006", busy, now.plusHours(1), 15, SlotStatus.OPEN);
        Slot booked = new Slot("SLT-007", busy, now.plusHours(1), 30, SlotStatus.BOOKED);
        Slot cancelled = new Slot("SLT-008", busy, now.plusHours(1), 30, SlotStatus.CANCELLED);
        Slot past = new Slot("SLT-009", busy, now.minusMinutes(1), 30, SlotStatus.OPEN);
        Slot offlineSlot = new Slot("SLT-010", offline, now.plusHours(1), 30, SlotStatus.OPEN);

        List<Slot> result = CandidateSlots.filter(appointment,
                List.of(later, tooShort, ownCurrent, booked, cancelled, past, earlier, offlineSlot),
                now);

        assertThat(result).extracting(Slot::getId).containsExactly("SLT-004", "SLT-005");
    }
}
