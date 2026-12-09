package com.slotmind.scheduling.rule;

import com.slotmind.domain.model.Specialty;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.StrategyType;
import com.slotmind.scheduling.ReassignmentCandidate;
import com.slotmind.scheduling.RescheduleRequest;
import com.slotmind.scheduling.SchedulingStrategy;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class RuleBasedSchedulingStrategy implements SchedulingStrategy {

    @Override
    public StrategyType type() {
        return StrategyType.RULE_BASED;
    }

    @Override
    public List<ReassignmentCandidate> recommend(RescheduleRequest request) {
        if (request == null || request.getCandidateSlots().isEmpty()) {
            return List.of();
        }

        List<Slot> candidates = request.getCandidateSlots().stream()
                .sorted(Comparator.comparing(Slot::getStartTime).thenComparing(Slot::getId))
                .toList();

        String ownProviderId = request.getCurrentProvider().getId();
        Specialty ownSpecialty = request.getCurrentProvider().getSpecialty();
        Map<String, ReassignmentCandidate> ranked = new LinkedHashMap<>();

        candidates.stream()
                .filter(slot -> slot.getProvider().getId().equals(ownProviderId))
                .forEach(slot -> ranked.put(slot.getId(),
                        new ReassignmentCandidate(slot, slot.getProvider(), true, false, 0.90,
                                "The patient's own clinician has an appointment time available.")));

        candidates.stream()
                .filter(slot -> !slot.getProvider().getId().equals(ownProviderId)
                        && slot.getProvider().getSpecialty() == ownSpecialty)
                .sorted(Comparator.comparing(Slot::getStartTime).thenComparing(Slot::getId))
                .forEach(slot -> ranked.putIfAbsent(slot.getId(),
                        new ReassignmentCandidate(slot, slot.getProvider(), false, true, 0.75,
                                "The appointment can move to " + slot.getProvider().getName()
                                        + ", another clinician with the same specialty.")));

        return ranked.values().stream()
                .sorted(Comparator
                        .comparingDouble(ReassignmentCandidate::getConfidence).reversed()
                        .thenComparing(ReassignmentCandidate::getStartTime)
                        .thenComparing(ReassignmentCandidate::getSlotId))
                .limit(3)
                .toList();
    }
}
