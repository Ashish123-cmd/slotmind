package com.slotmind.service;

import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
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
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("AC-CONC-02/09 concurrent accepts")
class ConcurrentAcceptTest {

    private static final String APPOINTMENT_ONE = "APT-921";
    private static final String APPOINTMENT_TWO = "APT-922";
    private static final String SUGGESTION_ONE = "SUG-921";
    private static final String SUGGESTION_TWO = "SUG-922";

    @Autowired private AcceptSuggestionService acceptService;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private ProviderRepository providerRepository;
    @Autowired private SlotRepository slotRepository;
    @Autowired private SuggestionRepository suggestionRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    @AfterEach
    void removeFixtures() {
        jdbc.update("delete from reschedule_suggestions where id in (?, ?)", SUGGESTION_ONE, SUGGESTION_TWO);
        jdbc.update("delete from appointments where id in (?, ?)", APPOINTMENT_ONE, APPOINTMENT_TWO);
        jdbc.update("update slots set status='OPEN' where id='SLT-005'");
    }

    @Test
    @DisplayName("AC-CONC-02/09 two appointments racing for the same open slot have exactly one winner")
    void concurrentAcceptsCannotDoubleBook() throws Exception {
        createFixtures();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<String> first = executor.submit(() -> tryAccept(SUGGESTION_ONE, ready, start));
            Future<String> second = executor.submit(() -> tryAccept(SUGGESTION_TWO, ready, start));
            ready.await();
            start.countDown();

            List<String> outcomes = List.of(first.get(), second.get());
            assertThat(outcomes).containsExactlyInAnyOrder("accepted", "conflict");
            assertThat(jdbc.queryForObject("select status from slots where id='SLT-005'", String.class))
                    .isEqualTo("BOOKED");
            assertThat(jdbc.queryForObject(
                    "select count(*) from appointments where slot_id='SLT-005' and status='RESCHEDULED'",
                    Integer.class)).isEqualTo(1);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private void createFixtures() {
        jdbc.update("update slots set status='OPEN' where id='SLT-005'");
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Provider provider = providerRepository.findById("PRV-001").orElseThrow();
            Slot firstSlot = slotRepository.findById("SLT-001").orElseThrow();
            Slot secondSlot = slotRepository.findById("SLT-002").orElseThrow();
            Appointment first = new Appointment(APPOINTMENT_ONE, "Race Patient One", AppointmentType.ROUTINE,
                    AppointmentStatus.RESCHEDULE_PENDING, provider, firstSlot, 30, LocalDateTime.now());
            Appointment second = new Appointment(APPOINTMENT_TWO, "Race Patient Two", AppointmentType.ROUTINE,
                    AppointmentStatus.RESCHEDULE_PENDING, provider, secondSlot, 30, LocalDateTime.now());
            appointmentRepository.saveAll(List.of(first, second));
            suggestionRepository.saveAll(List.of(
                    suggestion(SUGGESTION_ONE, APPOINTMENT_ONE),
                    suggestion(SUGGESTION_TWO, APPOINTMENT_TWO)));
        });
    }

    private RescheduleSuggestion suggestion(String id, String appointmentId) {
        return new RescheduleSuggestion(id, appointmentId, "SLT-005", "PRV-004", 0.75,
                "An appointment time is available with another clinician.",
                SuggestionStatus.PENDING, TriggerReason.INITIAL, StrategyType.RULE_BASED, LocalDateTime.now());
    }

    private String tryAccept(String suggestionId, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        start.await();
        try {
            acceptService.accept(suggestionId);
            return "accepted";
        } catch (OptimisticLockingFailureException | com.slotmind.domain.exception.SuggestionConflict conflict) {
            return "conflict";
        }
    }
}
