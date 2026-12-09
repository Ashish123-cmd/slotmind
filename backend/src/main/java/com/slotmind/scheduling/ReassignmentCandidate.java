package com.slotmind.scheduling;

import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.Slot;

import java.time.LocalDateTime;
import java.util.Objects;

/** One ranked re-scheduling choice returned by a strategy. */
public final class ReassignmentCandidate {

    private final String slotId;
    private final String providerId;
    private final boolean sameProvider;
    private final boolean alternateProvider;
    private final double confidence;
    private final String reasoning;
    private final LocalDateTime startTime;

    public ReassignmentCandidate(Slot slot, Provider provider, boolean sameProvider,
                                 boolean alternateProvider, double confidence, String reasoning) {
        this(Objects.requireNonNull(slot, "slot").getId(),
                Objects.requireNonNull(provider, "provider").getId(),
                sameProvider, alternateProvider, confidence, reasoning, slot.getStartTime());
    }

    public ReassignmentCandidate(String slotId, String providerId, boolean sameProvider,
                                 boolean alternateProvider, double confidence, String reasoning,
                                 LocalDateTime startTime) {
        this.slotId = Objects.requireNonNull(slotId, "slotId");
        this.providerId = Objects.requireNonNull(providerId, "providerId");
        this.sameProvider = sameProvider;
        this.alternateProvider = alternateProvider;
        this.confidence = clamp(confidence);
        this.reasoning = Objects.requireNonNull(reasoning, "reasoning");
        this.startTime = Objects.requireNonNull(startTime, "startTime");
    }

    public static double clamp(double confidence) {
        if (Double.isNaN(confidence)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, confidence));
    }

    public String getSlotId() { return slotId; }
    public String getRecommendedSlotId() { return slotId; }
    public String slotId() { return slotId; }
    public String getProviderId() { return providerId; }
    public String getAlternateProviderId() { return alternateProvider ? providerId : null; }
    public boolean isSameProvider() { return sameProvider; }
    public boolean isAlternateProvider() { return alternateProvider; }
    public double getConfidence() { return confidence; }
    public String getReasoning() { return reasoning; }
    public LocalDateTime getStartTime() { return startTime; }
    public String providerId() { return providerId; }
    public boolean sameProvider() { return sameProvider; }
    public boolean alternateProvider() { return alternateProvider; }
    public double confidence() { return confidence; }
    public String reasoning() { return reasoning; }
    public LocalDateTime startTime() { return startTime; }
}
