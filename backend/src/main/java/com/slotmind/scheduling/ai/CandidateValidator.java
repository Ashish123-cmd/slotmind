package com.slotmind.scheduling.ai;

import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.Specialty;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.scheduling.ReassignmentCandidate;
import com.slotmind.scheduling.RescheduleRequest;
import com.slotmind.repository.ProviderRepository;
import com.slotmind.repository.SlotRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Revalidates an AI choice against the request and current persisted availability. */
@Component
public class CandidateValidator {

    private final SlotRepository slotRepository;
    private final ProviderRepository providerRepository;

    public CandidateValidator(SlotRepository slotRepository, ProviderRepository providerRepository) {
        this.slotRepository = slotRepository;
        this.providerRepository = providerRepository;
    }

    public Optional<ReassignmentCandidate> validate(ReassignmentCandidate candidate,
                                                    RescheduleRequest request) {
        if (candidate == null) {
            return Optional.empty();
        }
        Slot offered = request.getCandidateSlots().stream()
                .filter(slot -> slot.getId().equals(candidate.getSlotId()))
                .findFirst()
                .orElse(null);
        if (offered == null || !offered.getProvider().getId().equals(candidate.getProviderId())) {
            return Optional.empty();
        }

        SlotStatus currentStatus = slotRepository.findStatusById(offered.getId()).orElse(null);
        ProviderStatus currentProviderStatus =
                providerRepository.findStatusById(offered.getProvider().getId()).orElse(null);
        Specialty currentSpecialty = providerRepository.findSpecialtyById(offered.getProvider().getId())
                .orElse(null);
        if (currentStatus != SlotStatus.OPEN || currentProviderStatus == null
                || currentProviderStatus == ProviderStatus.OFFLINE || currentSpecialty == null
                || currentSpecialty != request.getCurrentProvider().getSpecialty()) {
            return Optional.empty();
        }

        boolean sameProvider = offered.getProvider().getId()
                .equals(request.getCurrentProvider().getId());
        return Optional.of(new ReassignmentCandidate(offered.getId(), offered.getProvider().getId(),
                sameProvider, !sameProvider, candidate.getConfidence(), candidate.getReasoning(),
                offered.getStartTime()));
    }
}
