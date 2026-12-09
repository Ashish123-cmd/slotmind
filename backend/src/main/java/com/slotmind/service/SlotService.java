package com.slotmind.service;

import com.slotmind.domain.exception.IllegalStateTransition;
import com.slotmind.domain.exception.ResourceNotFound;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.event.SlotStatusChangedEvent;
import com.slotmind.repository.SlotRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * P-11 — slot panel: list slots ordered by start time (AC-API-05) and flip a slot's status
 * through the state machine (AC-FND-03 / AC-DOM-05).
 *
 * <p>P-24 — a cancellation is the second trigger into the loop. Whether it produces a suggestion is not
 * decided here: the event states what happened, the agent finds the appointment that was on the slot
 * (AC-AGT-06), and cancelling an unbooked half-hour therefore costs one query and nothing else.
 */
@Service
public class SlotService {

    private final SlotRepository slotRepository;
    private final ApplicationEventPublisher eventPublisher;

    public SlotService(SlotRepository slotRepository, ApplicationEventPublisher eventPublisher) {
        this.slotRepository = Objects.requireNonNull(slotRepository, "slotRepository");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher");
    }

    @Transactional(readOnly = true)
    public List<Slot> listSlots(String status, String providerId) {
        if (status != null && providerId != null) {
            return slotRepository.findByStatusAndProviderIdOrderByStartTimeAsc(
                    SlotStatus.valueOf(status.toUpperCase()), providerId);
        }
        if (status != null) {
            return slotRepository.findByStatusOrderByStartTimeAsc(SlotStatus.valueOf(status.toUpperCase()));
        }
        if (providerId != null) {
            return slotRepository.findByProviderIdOrderByStartTimeAsc(providerId);
        }
        return slotRepository.findAll(Sort.by("startTime"));
    }

    @Transactional
    public Slot patchStatus(String id, SlotStatus status) {
        Slot slot = slotRepository.findById(id)
                .orElseThrow(() -> ResourceNotFound.slot(id));
        SlotStatus previous = slot.getStatus();
        slot.changeStatus(status); // throws IllegalStateTransition for illegal moves (AC-DOM-05)
        Slot saved = slotRepository.saveAndFlush(slot);
        eventPublisher.publishEvent(new SlotStatusChangedEvent(saved.getId(), previous, saved.getStatus()));
        return saved;
    }
}