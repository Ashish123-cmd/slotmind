package com.slotmind.repository;

import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.RescheduleSuggestion;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.domain.model.Specialty;
import com.slotmind.domain.model.StrategyType;
import com.slotmind.domain.model.SuggestionStatus;
import com.slotmind.domain.model.TriggerReason;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * P-06 — AC-DOM-14: the four aggregates map to the four Addendum A tables, and a suggestion persists
 * every field the API will later render, including the two nullable ones that carry the no-option
 * escalation (AC-AGT-10) and the {@code @Enumerated(STRING)} choice that keeps the database readable.
 */
@DataJpaTest
@ActiveProfiles("test")
@DisplayName("AC-DOM-14 entities map and suggestions persist every field")
class FullGraphPersistenceTest {

    @Autowired
    private AppointmentRepository appointmentRepository;
    @Autowired
    private ProviderRepository providerRepository;
    @Autowired
    private SlotRepository slotRepository;
    @Autowired
    private SuggestionRepository suggestionRepository;
    @Autowired
    private TestEntityManager entityManager;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("AC-DOM-14 the Addendum A rows map to entities field-for-field, so schema.sql is no longer needed")
    void seedRowsMapToEntities() {
        Appointment appointment = appointmentRepository.findById("APT-001").orElseThrow();

        assertThat(appointment.getPatientName()).isEqualTo("John Carter");
        assertThat(appointment.getAppointmentType()).isEqualTo(AppointmentType.ROUTINE);
        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(appointment.getDurationMinutes()).isEqualTo(30);
        assertThat(appointment.getCreatedAt()).isNotNull();

        assertThat(appointment.getProvider().getId()).isEqualTo("PRV-001");
        assertThat(appointment.getProvider().getName()).isEqualTo("Dr. Sarah Chen");
        assertThat(appointment.getProvider().getSpecialty()).isEqualTo(Specialty.GENERAL);
        assertThat(appointment.getProvider().getStatus()).isEqualTo(ProviderStatus.AVAILABLE);

        Slot slot = appointment.getSlot();
        assertThat(slot.getId()).isEqualTo("SLT-001");
        assertThat(slot.getStatus()).isEqualTo(SlotStatus.BOOKED);
        assertThat(slot.getStartTime()).isAfter(LocalDateTime.now());
        assertThat(slot.getVersion()).isZero();

        assertThat(providerRepository.count()).isEqualTo(5);
        assertThat(slotRepository.count()).isEqualTo(6);
        assertThat(appointmentRepository.count()).isEqualTo(4);
        assertThat(suggestionRepository.count()).isZero();
    }

    @Test
    @DisplayName("AC-DOM-14 a persisted suggestion keeps appointmentId, both nullable ids, confidence, reasoning, all three enums and createdAt")
    void suggestionPersistsEveryField() {
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

        Provider provider = providerRepository.save(
                new Provider("PRV-900", "Dr. Graph Grey", Specialty.SPECIALIST, ProviderStatus.AVAILABLE));
        Slot slot = slotRepository.save(
                new Slot("SLT-900", provider, now.plusHours(2), 30, SlotStatus.OPEN));
        appointmentRepository.save(new Appointment("APT-900", "Graph Patient", AppointmentType.URGENT,
                AppointmentStatus.RESCHEDULE_PENDING, provider, slot, 30, now));

        suggestionRepository.save(new RescheduleSuggestion("SUG-900", "APT-900", "SLT-901", "PRV-901", 0.75,
                "Same specialty, two hours later, and the clinician is free.", SuggestionStatus.PENDING,
                TriggerReason.SLOT_CANCELLED, StrategyType.RULE_BASED, now));
        suggestionRepository.save(new RescheduleSuggestion("SUG-901", "APT-900", null, null, 0.0,
                "Call the patient: no clinician has availability this week.", SuggestionStatus.PENDING,
                TriggerReason.PROVIDER_OFFLINE, StrategyType.AI, now.plusMinutes(1)));

        entityManager.flush();
        entityManager.clear();

        Appointment replayed = appointmentRepository.findById("APT-900").orElseThrow();
        assertThat(replayed.getPatientName()).isEqualTo("Graph Patient");
        assertThat(replayed.getStatus()).isEqualTo(AppointmentStatus.RESCHEDULE_PENDING);
        assertThat(replayed.getProvider().getId()).isEqualTo("PRV-900");
        assertThat(replayed.getSlot().getId()).isEqualTo("SLT-900");

        RescheduleSuggestion suggestion = suggestionRepository.findById("SUG-900").orElseThrow();
        assertThat(suggestion.getAppointmentId()).isEqualTo("APT-900");
        assertThat(suggestion.getRecommendedSlotId()).isEqualTo("SLT-901");
        assertThat(suggestion.getAlternateProviderId()).isEqualTo("PRV-901");
        assertThat(suggestion.getConfidence()).isEqualTo(0.75);
        assertThat(suggestion.getReasoning()).contains("Same specialty");
        assertThat(suggestion.getStatus()).isEqualTo(SuggestionStatus.PENDING);
        assertThat(suggestion.getTriggerReason()).isEqualTo(TriggerReason.SLOT_CANCELLED);
        assertThat(suggestion.getStrategyUsed()).isEqualTo(StrategyType.RULE_BASED);
        assertThat(suggestion.getCreatedAt()).isEqualTo(now);

        RescheduleSuggestion escalation = suggestionRepository.findById("SUG-901").orElseThrow();
        assertThat(escalation.getRecommendedSlotId()).isNull();
        assertThat(escalation.getAlternateProviderId()).isNull();
        assertThat(escalation.getConfidence()).isZero();
        assertThat(escalation.getTriggerReason()).isEqualTo(TriggerReason.PROVIDER_OFFLINE);
        assertThat(escalation.getStrategyUsed()).isEqualTo(StrategyType.AI);

        assertThat(text("select status from slots where id = 'SLT-900'")).isEqualTo("OPEN");
        assertThat(text("select appointment_type from appointments where id = 'APT-900'")).isEqualTo("URGENT");
        assertThat(text("select status from providers where id = 'PRV-900'")).isEqualTo("AVAILABLE");
        assertThat(text("select trigger_reason from reschedule_suggestions where id = 'SUG-900'"))
                .isEqualTo("SLOT_CANCELLED");
        assertThat(text("select strategy_used from reschedule_suggestions where id = 'SUG-901'")).isEqualTo("AI");
    }

    private String text(String sql) {
        return jdbc.queryForObject(sql, String.class);
    }
}
