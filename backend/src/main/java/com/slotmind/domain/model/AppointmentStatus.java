package com.slotmind.domain.model;

import java.util.Set;

/**
 * AC-DOM-01: the appointment lifecycle, and nothing else.
 *
 * <pre>
 * CONFIRMED ──▶ RESCHEDULE_PENDING ──▶ RESCHEDULED ──▶ COMPLETED
 *     └────────────────────────────────▶ COMPLETED
 * </pre>
 *
 * <p>{@code RESCHEDULED} is deliberately not terminal: a rescheduled patient still gets seen. Going
 * backwards (e.g. {@code COMPLETED -> RESCHEDULE_PENDING}) is an {@code IllegalStateTransition} — a
 * finished visit must not be dragged back into the re-scheduling queue by a stray event.
 */
public enum AppointmentStatus {

    CONFIRMED,
    RESCHEDULE_PENDING,
    RESCHEDULED,
    COMPLETED;

    private static final StateMachine<AppointmentStatus> MACHINE = StateMachine
            .<AppointmentStatus>named("Appointment")
            .allow(CONFIRMED, RESCHEDULE_PENDING, COMPLETED)
            .allow(RESCHEDULE_PENDING, RESCHEDULED)
            .allow(RESCHEDULED, COMPLETED)
            .build();

    /**
     * Returns {@code target} when the move is legal, otherwise throws
     * {@link com.slotmind.domain.exception.IllegalStateTransition} (AC-DOM-05).
     */
    public AppointmentStatus transitionTo(AppointmentStatus target) {
        return MACHINE.transition(this, target);
    }

    public boolean canReach(AppointmentStatus target) {
        return MACHINE.canTransition(this, target);
    }

    /** The legal destinations from this state; empty when this state is terminal. */
    public Set<AppointmentStatus> allowedTransitions() {
        return MACHINE.allowedFrom(this);
    }
}
