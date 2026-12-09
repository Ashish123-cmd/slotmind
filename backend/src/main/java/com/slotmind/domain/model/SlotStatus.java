package com.slotmind.domain.model;

import java.util.Set;

/**
 * AC-DOM-02: slot availability.
 *
 * <pre>
 * OPEN ──▶ BOOKED ──▶ OPEN          (accept frees the old slot: AC-CONC-01)
 *   │         │
 *   └─────────┴──▶ CANCELLED        (terminal — a cancelled slot never comes back)
 * </pre>
 *
 * <p>The asymmetry is the invariant that protects the demo: {@code BOOKED -> OPEN} is how a
 * re-schedule releases the original slot, while {@code CANCELLED} is a dead end so a cancelled room
 * cannot be silently double-booked later.
 */
public enum SlotStatus {

    OPEN,
    BOOKED,
    CANCELLED;

    private static final StateMachine<SlotStatus> MACHINE = StateMachine
            .<SlotStatus>named("Slot")
            .allow(OPEN, BOOKED, CANCELLED)
            .allow(BOOKED, OPEN, CANCELLED)
            .build();

    /**
     * Returns {@code target} when the move is legal, otherwise throws
     * {@link com.slotmind.domain.exception.IllegalStateTransition} (AC-DOM-05).
     */
    public SlotStatus transitionTo(SlotStatus target) {
        return MACHINE.transition(this, target);
    }

    public boolean canReach(SlotStatus target) {
        return MACHINE.canTransition(this, target);
    }

    /** The legal destinations from this state; empty when this state is terminal. */
    public Set<SlotStatus> allowedTransitions() {
        return MACHINE.allowedFrom(this);
    }
}
