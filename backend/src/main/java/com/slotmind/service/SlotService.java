package com.slotmind.service;

import com.slotmind.domain.exception.IllegalStateTransition;
import com.slotmind.domain.exception.ResourceNotFound;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.repository.SlotRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * P-11 — slot panel: list slots ordered by start time (AC-API-05) and flip a slot's status
 * through the state machine (AC-FND-03 / AC-DOM-05).
 */
@Service
public class SlotService {

    private final SlotRepository slotRepository;

    public SlotService(SlotRepository slotRepository) {
        this.slotRepository = Objects.requireNonNull(slotRepository, "slotRepository");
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
        slot.changeStatus(status); // throws IllegalStateTransition for illegal moves (AC-DOM-05)
        return slotRepository.saveAndFlush(slot);
    }
}