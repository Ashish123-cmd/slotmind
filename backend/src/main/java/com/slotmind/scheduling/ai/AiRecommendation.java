package com.slotmind.scheduling.ai;

/** Parsed model output before it is checked against the scheduling world. */
public record AiRecommendation(String slotId, String alternateProviderId,
                               double confidence, String reasoning) {
}
