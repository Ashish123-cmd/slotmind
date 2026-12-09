package com.slotmind.scheduling.ai;

import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.TriggerReason;
import com.slotmind.repository.AppointmentRepository;
import com.slotmind.repository.ProviderRepository;
import com.slotmind.repository.SlotRepository;
import com.slotmind.scheduling.ReassignmentCandidate;
import com.slotmind.scheduling.RescheduleRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("AC-AI-04..06 live candidate validation")
class CandidateValidatorTest {

    @Autowired private CandidateValidator validator;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private ProviderRepository providerRepository;
    @Autowired private SlotRepository slotRepository;
    @Autowired private JdbcTemplate jdbc;

    @Test
    @DisplayName("AC-AI-05 a slot booked after prompt creation is rejected")
    void rejectsCandidateThatWasBookedAfterPromptCreation() {
        RescheduleRequest request = request();
        ReassignmentCandidate candidate = candidate(request.getCandidateSlots().get(0));
        assertThat(validator.validate(candidate, request)).isPresent();

        jdbc.update("update slots set status='BOOKED' where id='SLT-005'");

        assertThat(validator.validate(candidate, request)).isEmpty();
    }

    @Test
    @DisplayName("AC-AI-04 a slot outside the request candidate list is rejected")
    void rejectsSlotNotInCandidateList() {
        RescheduleRequest request = request();
        Slot offered = slotRepository.findById("SLT-004").orElseThrow();

        assertThat(validator.validate(candidate(offered), request)).isEmpty();
    }

    @Test
    @DisplayName("AC-AI-06 an alternate provider that goes offline is rejected")
    void rejectsAlternateProviderThatWentOffline() {
        RescheduleRequest request = request();
        ReassignmentCandidate candidate = candidate(request.getCandidateSlots().get(0));
        jdbc.update("update providers set status='OFFLINE' where id='PRV-004'");

        assertThat(validator.validate(candidate, request)).isEmpty();
    }

    private RescheduleRequest request() {
        Appointment appointment = appointmentRepository.findDetailedById("APT-001").orElseThrow();
        Provider provider = providerRepository.findById("PRV-004").orElseThrow();
        Slot candidate = slotRepository.findById("SLT-005").orElseThrow();
        return new RescheduleRequest(appointment, TriggerReason.INITIAL,
                List.of(candidate), List.of(appointment.getProvider(), provider));
    }

    private ReassignmentCandidate candidate(Slot slot) {
        return new ReassignmentCandidate(slot, slot.getProvider(), false, true, 0.8, "Some reasoning.");
    }
}
