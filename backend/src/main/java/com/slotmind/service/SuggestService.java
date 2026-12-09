package com.slotmind.service;

import com.slotmind.config.SchedulingProperties;
import com.slotmind.domain.exception.ResourceNotFound;
import com.slotmind.domain.exception.SuggestionConflict;
import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.RescheduleSuggestion;
import com.slotmind.domain.model.Slot;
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
import com.slotmind.scheduling.ai.CandidateValidator;
import com.slotmind.scheduling.ai.ReasoningSanitiser;
import com.slotmind.scheduling.registry.StrategyRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class SuggestService {

    private static final Logger log = LoggerFactory.getLogger(SuggestService.class);
    private static final String ID_PREFIX = "SUG-";
    private static final String NO_CANDIDATE_REASON =
            "No suitable appointment time is available; please call the patient to rebook manually.";

    private final AppointmentRepository appointmentRepository;
    private final ProviderRepository providerRepository;
    private final SlotRepository slotRepository;
    private final SuggestionRepository suggestionRepository;
    private final StrategyRegistry strategyRegistry;
    private final SchedulingProperties schedulingProperties;
    private final CandidateValidator candidateValidator;
    private final ReasoningSanitiser reasoningSanitiser;

    public SuggestService(AppointmentRepository appointmentRepository, ProviderRepository providerRepository,
                          SlotRepository slotRepository, SuggestionRepository suggestionRepository,
                          StrategyRegistry strategyRegistry, SchedulingProperties schedulingProperties,
                          CandidateValidator candidateValidator, ReasoningSanitiser reasoningSanitiser) {
        this.appointmentRepository = Objects.requireNonNull(appointmentRepository, "appointmentRepository");
        this.providerRepository = Objects.requireNonNull(providerRepository, "providerRepository");
        this.slotRepository = Objects.requireNonNull(slotRepository, "slotRepository");
        this.suggestionRepository = Objects.requireNonNull(suggestionRepository, "suggestionRepository");
        this.strategyRegistry = Objects.requireNonNull(strategyRegistry, "strategyRegistry");
        this.schedulingProperties = Objects.requireNonNull(schedulingProperties, "schedulingProperties");
        this.candidateValidator = Objects.requireNonNull(candidateValidator, "candidateValidator");
        this.reasoningSanitiser = Objects.requireNonNull(reasoningSanitiser, "reasoningSanitiser");
    }

    /**
     * AC-AGT-13 — the desk's manual button. Same strategy contract as the loop, but a request the engine
     * cannot answer is an error the coordinator asked for ({@code 409 NO_CANDIDATE}), not a silent
     * escalation card: a human is standing there and can act on the message.
     */
    @Transactional
    public RescheduleSuggestion suggest(String appointmentId) {
        Appointment appointment = appointmentRepository.findDetailedById(appointmentId)
                .orElseThrow(() -> ResourceNotFound.appointment(appointmentId));
        if (appointment.getStatus() != AppointmentStatus.CONFIRMED
                && appointment.getStatus() != AppointmentStatus.RESCHEDULE_PENDING) {
            throw new SuggestionConflict(SuggestionConflict.APPOINTMENT_NOT_PENDING,
                    "Appointment " + appointmentId + " is not available for re-scheduling");
        }
        return createSuggestion(appointment, TriggerReason.INITIAL, false);
    }

    /**
     * AC-AGT-02/03/07/10 — the loop's entry point, one transaction per appointment.
     *
     * <p>Returns empty instead of throwing, because the caller is a background batch: "this appointment
     * needs nothing" (already decided, unknown, or already holding a pending suggestion for the same
     * reason) is a normal outcome there, while a failure that matters is an exception the batch isolates
     * (AC-AGT-12). The appointment's move to {@code RESCHEDULE_PENDING} and its suggestion are written by
     * the same transaction, so the desk never sees one without the other (AC-AGT-03).
     */
    @Transactional
    public Optional<RescheduleSuggestion> suggestForTrigger(String appointmentId, TriggerReason triggerReason) {
        Objects.requireNonNull(triggerReason, "triggerReason");
        Optional<Appointment> found = appointmentRepository.findDetailedById(appointmentId);
        if (found.isEmpty()) {
            log.warn("agent skipped unknown appointment {}", appointmentId);
            return Optional.empty();
        }
        Appointment appointment = found.get();
        if (appointment.getStatus() != AppointmentStatus.CONFIRMED
                && appointment.getStatus() != AppointmentStatus.RESCHEDULE_PENDING) {
            log.debug("agent skipped appointment {} because it is {}", appointmentId, appointment.getStatus());
            return Optional.empty();
        }
        // AC-AGT-07: the trigger is a state change, not a request for another row. A repeated offline
        // (or a second cancellation) while a proposal of the same reason is open must not duplicate it.
        if (suggestionRepository.existsByAppointmentIdAndTriggerReasonAndStatus(
                appointmentId, triggerReason, SuggestionStatus.PENDING)) {
            log.debug("agent skipped appointment {}; a {} suggestion is already pending",
                    appointmentId, triggerReason);
            return Optional.empty();
        }
        return Optional.of(createSuggestion(appointment, triggerReason, true));
    }

    /**
     * One strategy call, one suggestion — the shared core of both public entry points.
     *
     * <p>AC-AGT-09 lives in the AI branch: a configured AI strategy that returns nothing usable is not a
     * failure, it degrades to the rule engine and records {@code strategyUsed = RULE_BASED,
     * degraded = true} so the desk can see the proposal is weaker than usual.
     *
     * <p>AC-AGT-10 is {@code escalateWhenNoOption}: the loop persists a {@code PENDING} no-option card
     * (null slot, confidence 0, plain-English escalation) so an unreachable patient is never a silent
     * gap. The manual path keeps its 409 instead.
     */
    private RescheduleSuggestion createSuggestion(Appointment appointment, TriggerReason triggerReason,
                                                  boolean escalateWhenNoOption) {
        StrategyType configuredStrategy = schedulingProperties.getStrategy();
        SchedulingStrategy strategy = strategyRegistry.resolve(configuredStrategy);
        List<Slot> candidates = CandidateSlots.filter(
                appointment, slotRepository.findAllWithProviderOrderByStartTimeAsc(), LocalDateTime.now());
        RescheduleRequest request = new RescheduleRequest(appointment, triggerReason, candidates,
                providerRepository.findAllByOrderByIdAsc());

        ReassignmentCandidate recommendation;
        StrategyType strategyUsed;
        boolean degraded = false;
        if (configuredStrategy == StrategyType.AI) {
            Optional<ReassignmentCandidate> validated = strategy.recommend(request).stream()
                    .map(candidate -> candidateValidator.validate(candidate, request))
                    .flatMap(Optional::stream)
                    .findFirst();
            if (validated.isPresent()) {
                recommendation = validated.get();
                strategyUsed = StrategyType.AI;
            } else {
                recommendation = strategyRegistry.resolve(StrategyType.RULE_BASED)
                        .recommend(request).stream().findFirst().orElse(null);
                strategyUsed = StrategyType.RULE_BASED;
                degraded = true;
            }
        } else {
            recommendation = strategy.recommend(request).stream().findFirst().orElse(null);
            strategyUsed = strategy.type();
        }
        if (recommendation == null && !escalateWhenNoOption) {
            throw new SuggestionConflict(SuggestionConflict.NO_CANDIDATE, NO_CANDIDATE_REASON);
        }

        if (appointment.getStatus() == AppointmentStatus.CONFIRMED) {
            appointment.changeStatus(AppointmentStatus.RESCHEDULE_PENDING);
        }

        if (recommendation == null) {
            return suggestionRepository.save(new RescheduleSuggestion(
                    nextSuggestionId(), appointment.getId(), null, null, 0.0, NO_CANDIDATE_REASON,
                    SuggestionStatus.PENDING, triggerReason, strategyUsed, degraded, LocalDateTime.now()));
        }

        Slot recommendedSlot = candidates.stream()
                .filter(slot -> slot.getId().equals(recommendation.getSlotId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Selected slot " + recommendation.getSlotId() + " is not in the request candidates"));
        RescheduleSuggestion suggestion = new RescheduleSuggestion(
                nextSuggestionId(),
                appointment.getId(),
                recommendation.getSlotId(),
                recommendation.getAlternateProviderId(),
                ReassignmentCandidate.clamp(recommendation.getConfidence()),
                reasoningSanitiser.sanitise(recommendation.getReasoning(), recommendedSlot),
                SuggestionStatus.PENDING,
                triggerReason,
                strategyUsed,
                degraded,
                LocalDateTime.now());
        return suggestionRepository.save(suggestion);
    }

    /**
     * Mints the next {@code SUG-nnn} from the highest id present, mirroring the appointment series.
     *
     * <p>Assigned rather than generated because the demo reads ids aloud and the three-digit width keeps
     * them sortable. The read-then-write is safe for the loop as built — one trigger's fan-out runs
     * sequentially on a single worker — but two <em>simultaneous</em> triggers could mint the same id; the
     * loser's transaction is isolated per appointment (AC-AGT-12) and logged rather than lost silently.
     * A sequence would remove the caveat and is noted as a sprint-2 item.
     */
    private String nextSuggestionId() {
        int next = suggestionRepository.findTopByOrderByIdDesc()
                .map(RescheduleSuggestion::getId)
                .map(id -> Integer.parseInt(id.substring(ID_PREFIX.length())) + 1)
                .orElse(1);
        return ID_PREFIX + "%03d".formatted(next);
    }
}
