package com.slotmind.service;

import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.RescheduleSuggestion;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.StrategyType;
import com.slotmind.domain.model.SuggestionStatus;
import com.slotmind.domain.model.TriggerReason;
import com.slotmind.repository.AppointmentRepository;
import com.slotmind.repository.ProviderRepository;
import com.slotmind.repository.SlotRepository;
import com.slotmind.repository.SuggestionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("AC-CONC-08 accept transaction rollback")
class AcceptRollbackTest {

    private static final String APPOINTMENT = "APT-931";
    private static final String SUGGESTION = "SUG-931";

    @Autowired private AcceptSuggestionService acceptService;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private ProviderRepository providerRepository;
    @Autowired private SlotRepository slotRepository;
    @Autowired private SuggestionRepository suggestionRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    @AfterEach
    void removeFixtures() {
        jdbc.update("delete from reschedule_suggestions where id=?", SUGGESTION);
        jdbc.update("delete from appointments where id=?", APPOINTMENT);
    }

    @Test
    @DisplayName("AC-CONC-08 an exception before transaction commit rolls back every accept mutation")
    void exceptionRollsBackAppointmentSlotsAndSuggestion() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Provider provider = providerRepository.findById("PRV-001").orElseThrow();
            Slot oldSlot = slotRepository.findById("SLT-001").orElseThrow();
            appointmentRepository.save(new Appointment(APPOINTMENT, "Rollback Patient",
                    AppointmentType.ROUTINE, AppointmentStatus.RESCHEDULE_PENDING,
                    provider, oldSlot, 30, LocalDateTime.now()));
            suggestionRepository.save(new RescheduleSuggestion(SUGGESTION, APPOINTMENT, "SLT-005",
                    "PRV-004", 0.75, "A new appointment time is available.",
                    SuggestionStatus.PENDING, TriggerReason.INITIAL,
                    StrategyType.RULE_BASED, LocalDateTime.now()));
        });

        assertThatThrownBy(() -> new TransactionTemplate(transactionManager).execute(status -> {
            acceptService.accept(SUGGESTION);
            throw new IllegalStateException("simulated failure before commit");
        })).isInstanceOf(IllegalStateException.class)
                .hasMessage("simulated failure before commit");

        assertThat(text("select status from appointments where id=?", APPOINTMENT))
                .isEqualTo("RESCHEDULE_PENDING");
        assertThat(text("select slot_id from appointments where id=?", APPOINTMENT)).isEqualTo("SLT-001");
        assertThat(text("select status from slots where id='SLT-001'")).isEqualTo("BOOKED");
        assertThat(text("select status from slots where id='SLT-005'")).isEqualTo("OPEN");
        assertThat(text("select status from reschedule_suggestions where id=?", SUGGESTION))
                .isEqualTo("PENDING");
    }

    private String text(String sql, String id) {
        return jdbc.queryForObject(sql, String.class, id);
    }

    private String text(String sql) {
        return jdbc.queryForObject(sql, String.class);
    }
}
