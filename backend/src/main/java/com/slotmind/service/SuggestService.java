package com.slotmind.service;

import com.slotmind.config.SchedulingProperties;
import com.slotmind.domain.exception.ResourceNotFound;
import com.slotmind.domain.exception.SuggestionConflict;
import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.RescheduleSuggestion;
import com.slotmind.domain.model.StrategyType;
import com.slotmind.domain.model.SuggestionStatus;
import com.slotmind.domain.model.TriggerReason;
import com.slotmind.repository.AppointmentRepository;
import com.slotmind.repository.ProviderRepository;
import com.slotmind.repository.SlotRepository;
import com.slotmind.repository.SuggestionRepository;
import com.slotmind.scheduling.CandidateSlots;
import com.slotmind.scheduling.ReassignmentCandidate;
import com.slotmind.scheduling.RescheduleRequest;
import com.slotmind.scheduling.SchedulingStrategy;
import com.slotmind.scheduling.registry.StrategyRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
public class SuggestService {

    private static final String ID_PREFIX = "SUG-";
    private static final String NO_CANDIDATE_REASON =
            "No suitable appointment time is available; please call the patient to rebook manually.";

    private final AppointmentRepository appointmentRepository;
    private final ProviderRepository providerRepository;
    private final SlotRepository slotRepository;
    private final SuggestionRepository suggestionRepository;
    private final StrategyRegistry strategyRegistry;
    private final SchedulingProperties schedulingProperties;

    public SuggestService(AppointmentRepository appointmentRepository, ProviderRepository providerRepository,
                          SlotRepository slotRepository, SuggestionRepository suggestionRepository,
                          StrategyRegistry strategyRegistry, SchedulingProperties schedulingProperties) {
        this.appointmentRepository = Objects.requireNonNull(appointmentRepository, "appointmentRepository");
        this.providerRepository = Objects.requireNonNull(providerRepository, "providerRepository");
        this.slotRepository = Objects.requireNonNull(slotRepository, "slotRepository");
        this.suggestionRepository = Objects.requireNonNull(suggestionRepository, "suggestionRepository");
        this.strategyRegistry = Objects.requireNonNull(strategyRegistry, "strategyRegistry");
        this.schedulingProperties = Objects.requireNonNull(schedulingProperties, "schedulingProperties");
    }

    @Transactional
    public RescheduleSuggestion suggest(String appointmentId) {
        Appointment appointment = appointmentRepository.findDetailedById(appointmentId)
                .orElseThrow(() -> ResourceNotFound.appointment(appointmentId));
        if (appointment.getStatus() != AppointmentStatus.CONFIRMED
                && appointment.getStatus() != AppointmentStatus.RESCHEDULE_PENDING) {
            throw new SuggestionConflict(SuggestionConflict.APPOINTMENT_NOT_PENDING,
                    "Appointment " + appointmentId + " is not available for re-scheduling");
        }

        SchedulingStrategy strategy = strategyRegistry.resolve(schedulingProperties.getStrategy());
        List<com.slotmind.domain.model.Slot> candidates = CandidateSlots.filter(
                appointment, slotRepository.findAllWithProviderOrderByStartTimeAsc(), LocalDateTime.now());
        RescheduleRequest request = new RescheduleRequest(appointment, TriggerReason.INITIAL, candidates,
                providerRepository.findAllByOrderByIdAsc());
        List<ReassignmentCandidate> recommendations = strategy.recommend(request);
        if (recommendations.isEmpty()) {
            throw new SuggestionConflict(SuggestionConflict.NO_CANDIDATE, NO_CANDIDATE_REASON);
        }

        if (appointment.getStatus() == AppointmentStatus.CONFIRMED) {
            appointment.changeStatus(AppointmentStatus.RESCHEDULE_PENDING);
        }

        ReassignmentCandidate recommendation = recommendations.get(0);
        StrategyType strategyUsed = strategy.type();
        RescheduleSuggestion suggestion = new RescheduleSuggestion(
                nextSuggestionId(),
                appointment.getId(),
                recommendation.getSlotId(),
                recommendation.getAlternateProviderId(),
                ReassignmentCandidate.clamp(recommendation.getConfidence()),
                recommendation.getReasoning(),
                SuggestionStatus.PENDING,
                TriggerReason.INITIAL,
                strategyUsed,
                LocalDateTime.now());
        return suggestionRepository.save(suggestion);
    }

    private String nextSuggestionId() {
        int next = suggestionRepository.findTopByOrderByIdDesc()
                .map(RescheduleSuggestion::getId)
                .map(id -> Integer.parseInt(id.substring(ID_PREFIX.length())) + 1)
                .orElse(1);
        return ID_PREFIX + "%03d".formatted(next);
    }
}
