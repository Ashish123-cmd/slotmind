package com.slotmind.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * A re-scheduling proposal for one appointment (table {@code reschedule_suggestions}) — AC-DOM-14.
 *
 * <p><strong>Ids, not associations.</strong> The suggestion references the appointment and the
 * recommended slot by id on purpose: it is an event-log-ish record of what was proposed at a moment in
 * time, it must survive the slot being booked or cancelled afterwards (AC-CONC-03 re-checks the slot at
 * accept time), and it keeps the desk's list query free of lazy-load cycles (AC-API-06). The two ids are
 * nullable so the same table can carry the no-option escalation: {@code recommendedSlotId = null},
 * {@code confidence = 0.0}, human-readable reasoning (AC-AGT-10, D-5).
 *
 * <p>{@code reasoning} is capped at 400 characters in the schema itself, mirroring the sanitiser's
 * contract (AC-AI-09): a suggestion can never store an id-laden, essay-length AI reply.
 */
@Entity
@Table(name = "reschedule_suggestions")
public class RescheduleSuggestion {

    @Id
    @Column(name = "id", length = 16, nullable = false)
    private String id;

    @Column(name = "appointment_id", length = 16, nullable = false)
    private String appointmentId;

    /** Null exactly when this is a no-option escalation (AC-AGT-10). */
    @Column(name = "recommended_slot_id", length = 16)
    private String recommendedSlotId;

    /** Set only when the recommendation needs a different clinician (AC-ENG-03). */
    @Column(name = "alternate_provider_id", length = 16)
    private String alternateProviderId;

    @Column(name = "confidence", nullable = false)
    private double confidence;

    @Column(name = "reasoning", length = 400, nullable = false)
    private String reasoning;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16, nullable = false)
    private SuggestionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_reason", length = 24, nullable = false)
    private TriggerReason triggerReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "strategy_used", length = 16, nullable = false)
    private StrategyType strategyUsed;

    @Column(name = "degraded", nullable = false)
    private boolean degraded;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected RescheduleSuggestion() {
        // for JPA
    }

    public RescheduleSuggestion(String id, String appointmentId, String recommendedSlotId,
                                String alternateProviderId, double confidence, String reasoning,
                                SuggestionStatus status, TriggerReason triggerReason,
                                StrategyType strategyUsed, LocalDateTime createdAt) {
        this(id, appointmentId, recommendedSlotId, alternateProviderId, confidence, reasoning, status,
                triggerReason, strategyUsed, false, createdAt);
    }

    public RescheduleSuggestion(String id, String appointmentId, String recommendedSlotId,
                                String alternateProviderId, double confidence, String reasoning,
                                SuggestionStatus status, TriggerReason triggerReason,
                                StrategyType strategyUsed, boolean degraded, LocalDateTime createdAt) {
        this.id = Objects.requireNonNull(id, "suggestion id");
        this.appointmentId = Objects.requireNonNull(appointmentId, "suggestion appointmentId");
        this.recommendedSlotId = recommendedSlotId;
        this.alternateProviderId = alternateProviderId;
        this.confidence = confidence;
        this.reasoning = Objects.requireNonNull(reasoning, "suggestion reasoning");
        this.status = Objects.requireNonNull(status, "suggestion status");
        this.triggerReason = Objects.requireNonNull(triggerReason, "suggestion triggerReason");
        this.strategyUsed = Objects.requireNonNull(strategyUsed, "suggestion strategyUsed");
        this.degraded = degraded;
        this.createdAt = Objects.requireNonNull(createdAt, "suggestion createdAt");
    }

    /** AC-DOM-04 / AC-DOM-05: a decided suggestion can never be re-decided. */
    public void changeStatus(SuggestionStatus target) {
        this.status = this.status.transitionTo(target);
    }

    /** False for the no-option escalation, which has nothing to accept (AC-CONC-10). */
    public boolean hasRecommendation() {
        return recommendedSlotId != null;
    }

    public String getId() {
        return id;
    }

    public String getAppointmentId() {
        return appointmentId;
    }

    public String getRecommendedSlotId() {
        return recommendedSlotId;
    }

    public String getAlternateProviderId() {
        return alternateProviderId;
    }

    public double getConfidence() {
        return confidence;
    }

    public String getReasoning() {
        return reasoning;
    }

    public SuggestionStatus getStatus() {
        return status;
    }

    public TriggerReason getTriggerReason() {
        return triggerReason;
    }

    public StrategyType getStrategyUsed() {
        return strategyUsed;
    }

    public boolean isDegraded() {
        return degraded;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public String toString() {
        return "RescheduleSuggestion[" + id + " for " + appointmentId + " -> " + recommendedSlotId
                + " " + triggerReason + " " + status + "]";
    }
}
