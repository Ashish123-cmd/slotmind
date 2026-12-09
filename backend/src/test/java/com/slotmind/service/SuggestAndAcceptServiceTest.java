package com.slotmind.service;

import com.slotmind.domain.exception.SuggestionConflict;
import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.RescheduleSuggestion;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SuggestionStatus;
import com.slotmind.domain.model.StrategyType;
import com.slotmind.domain.model.TriggerReason;
import com.slotmind.repository.AppointmentRepository;
import com.slotmind.repository.SuggestionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MockMvc;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("Phase 3 suggestion workflows")
class SuggestAndAcceptServiceTest {

    @Autowired private MockMvc mvc;
    @Autowired private AcceptSuggestionService acceptService;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private SuggestionRepository suggestionRepository;
    @Autowired private JdbcTemplate jdbc;
    @PersistenceContext private EntityManager entityManager;

    @Test
    @DisplayName("AC-AGT-13 manual suggest uses the strategy and moves the appointment to pending")
    void manualSuggestCreatesPendingSuggestion() throws Exception {
        mvc.perform(post("/appointments/APT-001/suggest"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.triggerReason").value("INITIAL"))
                .andExpect(jsonPath("$.recommendedSlotId").value("SLT-005"));

        assertThat(text("select status from appointments where id='APT-001'"))
                .isEqualTo("RESCHEDULE_PENDING");
        assertThat(count("reschedule_suggestions")).isEqualTo(1);
    }

    @Test
    @DisplayName("AC-CONC-01 accepting atomically reschedules the appointment and swaps slots")
    void acceptSwapsAppointmentAndSlots() {
        persistPendingSuggestion("SUG-901", "APT-001", "SLT-005", SuggestionStatus.PENDING);

        RescheduleSuggestion accepted = acceptService.accept("SUG-901");

        assertThat(accepted.getStatus()).isEqualTo(SuggestionStatus.ACCEPTED);
        assertThat(text("select status from appointments where id='APT-001'"))
                .isEqualTo("RESCHEDULED");
        assertThat(text("select slot_id from appointments where id='APT-001'")).isEqualTo("SLT-005");
        assertThat(text("select provider_id from appointments where id='APT-001'")).isEqualTo("PRV-004");
        assertThat(text("select status from slots where id='SLT-001'")).isEqualTo("OPEN");
        assertThat(text("select status from slots where id='SLT-005'")).isEqualTo("BOOKED");
        assertThat(text("select status from reschedule_suggestions where id='SUG-901'"))
                .isEqualTo("ACCEPTED");
    }

    @Test
    @DisplayName("AC-CONC-03 a slot booked after suggestion creation conflicts without deciding the suggestion")
    void bookedTargetLeavesSuggestionPending() throws Exception {
        persistPendingSuggestion("SUG-902", "APT-001", "SLT-005", SuggestionStatus.PENDING);
        jdbc.update("update slots set status='BOOKED' where id='SLT-005'");

        mvc.perform(patch("/suggestions/SUG-902").contentType("application/json")
                        .content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_ALREADY_BOOKED"));
        assertThat(text("select status from reschedule_suggestions where id='SUG-902'"))
                .isEqualTo("PENDING");
    }

    @Test
    @DisplayName("AC-CONC-04 an already decided suggestion cannot be accepted again")
    void nonPendingSuggestionCannotBeAccepted() {
        persistPendingSuggestion("SUG-903", "APT-001", "SLT-005", SuggestionStatus.ACCEPTED);

        assertThatThrownBy(() -> acceptService.accept("SUG-903"))
                .isInstanceOf(SuggestionConflict.class)
                .extracting("code").isEqualTo(SuggestionConflict.SUGGESTION_NOT_PENDING);
        assertThat(text("select status from reschedule_suggestions where id='SUG-903'"))
                .isEqualTo("ACCEPTED");
    }

    @Test
    @DisplayName("AC-CONC-10 a no-option suggestion cannot be accepted")
    void noOptionSuggestionCannotBeAccepted() {
        persistPendingSuggestion("SUG-904", "APT-001", null, SuggestionStatus.PENDING);

        assertThatThrownBy(() -> acceptService.accept("SUG-904"))
                .isInstanceOf(SuggestionConflict.class)
                .extracting("code").isEqualTo(SuggestionConflict.NOTHING_TO_ACCEPT);
        assertThat(text("select status from reschedule_suggestions where id='SUG-904'"))
                .isEqualTo("PENDING");
    }

    @Test
    @DisplayName("AC-CONC-07 rejecting leaves the appointment pending and does not change slots")
    void rejectDoesNotTouchAppointmentOrSlots() throws Exception {
        persistPendingSuggestion("SUG-905", "APT-001", "SLT-005", SuggestionStatus.PENDING);

        mvc.perform(patch("/suggestions/SUG-905").contentType("application/json")
                        .content("{\"status\":\"REJECTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        assertThat(text("select status from appointments where id='APT-001'"))
                .isEqualTo("RESCHEDULE_PENDING");
        assertThat(text("select status from slots where id='SLT-001'")).isEqualTo("BOOKED");
        assertThat(text("select status from slots where id='SLT-005'")).isEqualTo("OPEN");
    }

    @Test
    @DisplayName("AC-CONC-06 accepting a suggestion supersedes pending siblings")
    void acceptSupersedesPendingSiblings() {
        persistPendingSuggestion("SUG-906", "APT-001", "SLT-005", SuggestionStatus.PENDING);
        persistPendingSuggestion("SUG-907", "APT-001", "SLT-005", SuggestionStatus.PENDING);

        acceptService.accept("SUG-906");

        assertThat(text("select status from reschedule_suggestions where id='SUG-906'"))
                .isEqualTo("ACCEPTED");
        assertThat(text("select status from reschedule_suggestions where id='SUG-907'"))
                .isEqualTo("SUPERSEDED");
    }

    @Test
    @DisplayName("AC-CONC-02 two HTTP accepts for the same slot return one success and one conflict")
    void collidingHttpAcceptsHaveOneWinner() throws Exception {
        persistPendingSuggestion("SUG-909", "APT-001", "SLT-005", SuggestionStatus.PENDING);
        Provider provider = appointmentRepository.findDetailedById("APT-001").orElseThrow().getProvider();
        Slot oldSlot = appointmentRepository.findDetailedById("APT-002").orElseThrow().getSlot();
        appointmentRepository.save(new Appointment("APT-923", "Collision Patient", AppointmentType.ROUTINE,
                AppointmentStatus.RESCHEDULE_PENDING, provider, oldSlot, 30, LocalDateTime.now()));
        suggestionRepository.save(new RescheduleSuggestion("SUG-910", "APT-923", "SLT-005",
                "PRV-004", 0.75, "An appointment time is available with another clinician.",
                SuggestionStatus.PENDING, TriggerReason.INITIAL, StrategyType.RULE_BASED, LocalDateTime.now()));

        mvc.perform(patch("/suggestions/SUG-909").contentType("application/json")
                        .content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/suggestions/SUG-910").contentType("application/json")
                        .content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_ALREADY_BOOKED"));
        assertThat(text("select status from reschedule_suggestions where id='SUG-910'"))
                .isEqualTo("PENDING");
    }

    @Test
    @DisplayName("AC-API-11 PENDING cannot be submitted as a client decision")
    void pendingIsNotAClientDecision() throws Exception {
        persistPendingSuggestion("SUG-908", "APT-001", "SLT-005", SuggestionStatus.PENDING);

        mvc.perform(patch("/suggestions/SUG-908").contentType("application/json")
                        .content("{\"status\":\"PENDING\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(text("select status from reschedule_suggestions where id='SUG-908'"))
                .isEqualTo("PENDING");
    }

    private void persistPendingSuggestion(String id, String appointmentId, String slotId,
                                          SuggestionStatus status) {
        Appointment appointment = appointmentRepository.findDetailedById(appointmentId).orElseThrow();
        if (appointment.getStatus() == AppointmentStatus.CONFIRMED) {
            appointment.changeStatus(AppointmentStatus.RESCHEDULE_PENDING);
        }
        suggestionRepository.save(new RescheduleSuggestion(id, appointmentId, slotId,
                slotId == null ? null : "PRV-004", slotId == null ? 0.0 : 0.75,
                "A suitable appointment time is available with another clinician.",
                status, TriggerReason.INITIAL, StrategyType.RULE_BASED, LocalDateTime.now()));
    }

    private String text(String sql) {
        entityManager.flush();
        return jdbc.queryForObject(sql, String.class);
    }

    private int count(String table) {
        entityManager.flush();
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }
}
