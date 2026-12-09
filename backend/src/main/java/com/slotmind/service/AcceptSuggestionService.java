package com.slotmind.service;

import com.slotmind.domain.exception.ResourceNotFound;
import com.slotmind.domain.exception.SuggestionConflict;
import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.RescheduleSuggestion;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.domain.model.SuggestionStatus;
import com.slotmind.repository.AppointmentRepository;
import com.slotmind.repository.SlotRepository;
import com.slotmind.repository.SuggestionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
public class AcceptSuggestionService {

    private final SuggestionRepository suggestionRepository;
    private final AppointmentRepository appointmentRepository;
    private final SlotRepository slotRepository;
    public AcceptSuggestionService(SuggestionRepository suggestionRepository,
                                   AppointmentRepository appointmentRepository,
                                   SlotRepository slotRepository) {
        this.suggestionRepository = Objects.requireNonNull(suggestionRepository, "suggestionRepository");
        this.appointmentRepository = Objects.requireNonNull(appointmentRepository, "appointmentRepository");
        this.slotRepository = Objects.requireNonNull(slotRepository, "slotRepository");
    }

    @Transactional
    public RescheduleSuggestion accept(String suggestionId) {
        RescheduleSuggestion suggestion = findSuggestion(suggestionId);
        requirePending(suggestion);
        if (!suggestion.hasRecommendation()) {
            throw new SuggestionConflict(SuggestionConflict.NOTHING_TO_ACCEPT,
                    "Suggestion " + suggestionId + " has no appointment slot to accept");
        }

        Appointment appointment = appointmentRepository.findDetailedById(suggestion.getAppointmentId())
                .orElseThrow(() -> ResourceNotFound.appointment(suggestion.getAppointmentId()));
        if (appointment.getStatus() != AppointmentStatus.RESCHEDULE_PENDING) {
            throw new SuggestionConflict(SuggestionConflict.APPOINTMENT_NOT_PENDING,
                    "Appointment " + appointment.getId() + " is not pending re-scheduling");
        }

        Slot newSlot = slotRepository.findById(suggestion.getRecommendedSlotId())
                .orElseThrow(() -> ResourceNotFound.slot(suggestion.getRecommendedSlotId()));
        if (!newSlot.isOpen()) {
            throw slotAlreadyBooked(newSlot.getId());
        }
        Provider newProvider = newSlot.getProvider();
        Slot oldSlot = appointment.getSlot();

        newSlot.changeStatus(SlotStatus.BOOKED);
        oldSlot.changeStatus(SlotStatus.OPEN);
        appointment.rescheduleTo(newProvider, newSlot);
        suggestion.changeStatus(SuggestionStatus.ACCEPTED);

        List<RescheduleSuggestion> siblings = suggestionRepository.findByAppointmentIdAndStatusAndIdNot(
                appointment.getId(), SuggestionStatus.PENDING, suggestion.getId());
        siblings.forEach(sibling -> sibling.changeStatus(SuggestionStatus.SUPERSEDED));

        slotRepository.saveAndFlush(newSlot);
        return suggestion;
    }

    @Transactional
    public RescheduleSuggestion reject(String suggestionId) {
        RescheduleSuggestion suggestion = findSuggestion(suggestionId);
        requirePending(suggestion);
        suggestion.changeStatus(SuggestionStatus.REJECTED);
        return suggestion;
    }

    private RescheduleSuggestion findSuggestion(String id) {
        return suggestionRepository.findById(id).orElseThrow(() -> ResourceNotFound.suggestion(id));
    }

    private static void requirePending(RescheduleSuggestion suggestion) {
        if (suggestion.getStatus() != SuggestionStatus.PENDING) {
            throw new SuggestionConflict(SuggestionConflict.SUGGESTION_NOT_PENDING,
                    "Suggestion " + suggestion.getId() + " is not pending");
        }
    }

    private static SuggestionConflict slotAlreadyBooked(String slotId) {
        return new SuggestionConflict(SuggestionConflict.SLOT_ALREADY_BOOKED,
                "Slot " + slotId + " is no longer available");
    }
}
