package com.slotmind.web.dto;

import com.slotmind.domain.model.RescheduleSuggestion;
import com.slotmind.domain.model.StrategyType;
import com.slotmind.domain.model.SuggestionStatus;
import com.slotmind.domain.model.TriggerReason;

import java.time.LocalDateTime;

public record SuggestionResponse(String id, String appointmentId, String recommendedSlotId,
                                 String alternateProviderId, double confidence, String reasoning,
                                 SuggestionStatus status, TriggerReason triggerReason,
                                 StrategyType strategyUsed, boolean degraded, LocalDateTime createdAt) {

    public static SuggestionResponse from(RescheduleSuggestion suggestion) {
        return new SuggestionResponse(suggestion.getId(), suggestion.getAppointmentId(),
                suggestion.getRecommendedSlotId(), suggestion.getAlternateProviderId(),
                suggestion.getConfidence(), suggestion.getReasoning(), suggestion.getStatus(),
                suggestion.getTriggerReason(), suggestion.getStrategyUsed(), suggestion.isDegraded(),
                suggestion.getCreatedAt());
    }
}
