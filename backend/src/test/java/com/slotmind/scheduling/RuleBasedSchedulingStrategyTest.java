package com.slotmind.scheduling;

import com.slotmind.config.SchedulingProperties;
import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.domain.model.Specialty;
import com.slotmind.domain.model.StrategyType;
import com.slotmind.domain.model.TriggerReason;
import com.slotmind.scheduling.registry.StrategyRegistry;
import com.slotmind.scheduling.rule.RuleBasedSchedulingStrategy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("AC-ENG-01..12 scheduling strategy")
class RuleBasedSchedulingStrategyTest {

    @Test
    @DisplayName("AC-ENG-02 same-provider open slot is ranked first")
    void sameProviderRanksFirst() {
        LocalDateTime now = LocalDateTime.now();
        Provider own = new Provider("PRV-001", "Dr. Chen", Specialty.GENERAL, ProviderStatus.AVAILABLE);
        Slot current = new Slot("SLT-001", own, now.plusHours(1), 30, SlotStatus.BOOKED);
        Slot ownOpen = new Slot("SLT-003", own, now.plusHours(2), 30, SlotStatus.OPEN);
        Appointment appointment = new Appointment("APT-001", "John Carter", AppointmentType.ROUTINE,
                AppointmentStatus.CONFIRMED, own, current, 30, now.minusDays(1));
        RescheduleRequest request = new RescheduleRequest(appointment, TriggerReason.INITIAL,
                List.of(ownOpen), List.of(own));

        List<ReassignmentCandidate> result = new RuleBasedSchedulingStrategy().recommend(request);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getSlotId()).isEqualTo("SLT-003");
        assertThat(result.get(0).isSameProvider()).isTrue();
        assertThat(result.get(0).getConfidence()).isEqualTo(0.90);
    }

    @Test
    @DisplayName("AC-ENG-03 specialty fallback names the alternate clinician")
    void specialtyFallback() {
        LocalDateTime now = LocalDateTime.now();
        Provider own = new Provider("PRV-001", "Dr. Chen", Specialty.GENERAL, ProviderStatus.AVAILABLE);
        Provider alternate = new Provider("PRV-004", "Dr. Meera Verma", Specialty.GENERAL, ProviderStatus.AVAILABLE);
        Slot current = new Slot("SLT-001", own, now.plusHours(1), 30, SlotStatus.BOOKED);
        Slot alternateSlot = new Slot("SLT-005", alternate, now.plusHours(2), 30, SlotStatus.OPEN);
        Appointment appointment = new Appointment("APT-001", "John Carter", AppointmentType.ROUTINE,
                AppointmentStatus.CONFIRMED, own, current, 30, now.minusDays(1));

        RescheduleRequest request = new RescheduleRequest(appointment, TriggerReason.PROVIDER_OFFLINE,
                List.of(alternateSlot), List.of(own, alternate));
        List<ReassignmentCandidate> result = new RuleBasedSchedulingStrategy().recommend(request);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).isAlternateProvider()).isTrue();
        assertThat(result.get(0).getConfidence()).isEqualTo(0.75);
        assertThat(result.get(0).getReasoning()).contains("Dr. Meera Verma");
    }

    @Test
    @DisplayName("AC-ENG-04/08 no match is empty and at most three distinct alternatives are returned")
    void noMatchAndAlternativeLimit() {
        LocalDateTime now = LocalDateTime.now();
        Provider own = new Provider("PRV-001", "Dr. Chen", Specialty.GENERAL, ProviderStatus.AVAILABLE);
        Provider differentSpecialty = new Provider("PRV-002", "Dr. Rao", Specialty.SPECIALIST,
                ProviderStatus.AVAILABLE);
        Slot current = new Slot("SLT-001", own, now.plusHours(1), 30, SlotStatus.BOOKED);
        Appointment appointment = new Appointment("APT-001", "John Carter", AppointmentType.ROUTINE,
                AppointmentStatus.CONFIRMED, own, current, 30, now.minusDays(1));
        RuleBasedSchedulingStrategy strategy = new RuleBasedSchedulingStrategy();

        assertThat(strategy.recommend(new RescheduleRequest(appointment, TriggerReason.INITIAL,
                List.of(new Slot("SLT-010", differentSpecialty, now.plusHours(2), 30, SlotStatus.OPEN)),
                List.of(own, differentSpecialty)))).isEmpty();

        List<Slot> sameProviderSlots = List.of(
                new Slot("SLT-002", own, now.plusHours(2), 30, SlotStatus.OPEN),
                new Slot("SLT-003", own, now.plusHours(3), 30, SlotStatus.OPEN),
                new Slot("SLT-004", own, now.plusHours(4), 30, SlotStatus.OPEN),
                new Slot("SLT-005", own, now.plusHours(5), 30, SlotStatus.OPEN));
        List<ReassignmentCandidate> recommendations = strategy.recommend(
                new RescheduleRequest(appointment, TriggerReason.INITIAL, sameProviderSlots, List.of(own)));

        assertThat(recommendations).hasSize(3).extracting(ReassignmentCandidate::getSlotId)
                .containsExactly("SLT-002", "SLT-003", "SLT-004");
    }

    @Test
    @DisplayName("AC-ENG-09 missing configured strategy fails fast")
    void registryFailsForMissingStrategy() {
        SchedulingProperties properties = new SchedulingProperties();
        properties.setStrategy(StrategyType.AI);

        assertThatThrownBy(() -> new StrategyRegistry(List.of(new RuleBasedSchedulingStrategy()), properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AI");
    }

    @Test
    @DisplayName("AC-ENG-12 a third strategy can be registered and selected")
    void thirdStrategyIsSelectable() {
        StrategyRegistry registry = new StrategyRegistry(List.of());
        SchedulingStrategy third = new SchedulingStrategy() {
            @Override
            public List<ReassignmentCandidate> recommend(RescheduleRequest request) {
                return List.of();
            }

            @Override
            public StrategyType type() {
                return StrategyType.ROOM_AWARE;
            }
        };
        registry.register(third);

        assertThat(registry.resolve(StrategyType.ROOM_AWARE)).isSameAs(third);
    }

    @Test
    @DisplayName("AC-DOM-15 candidate confidence is clamped")
    void confidenceIsClamped() {
        Slot slot = new Slot("SLT-001", new Provider("PRV-001", "Dr", Specialty.GENERAL,
                        ProviderStatus.AVAILABLE),
                LocalDateTime.now().plusHours(1), 30, SlotStatus.OPEN);
        Provider provider = slot.getProvider();

        assertThat(new ReassignmentCandidate(slot, provider, true, false, 1.7, "ok").getConfidence())
                .isEqualTo(1.0);
        assertThat(new ReassignmentCandidate(slot, provider, true, false, -1, "ok").getConfidence())
                .isEqualTo(0.0);
    }
}
