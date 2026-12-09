package com.slotmind.scheduling;

import com.slotmind.domain.model.StrategyType;

import java.util.List;

@FunctionalInterface
public interface SchedulingStrategy {

    List<ReassignmentCandidate> recommend(RescheduleRequest request);

    default StrategyType type() {
        return StrategyType.RULE_BASED;
    }
}
