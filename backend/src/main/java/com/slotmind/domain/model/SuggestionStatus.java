package com.slotmind.domain.model;

import java.util.Set;

/**
 * AC-DOM-04: a suggestion is decided exactly once.
 *
 * <pre>
 * PENDING ──▶ ACCEPTED
 *    ├─────▶ REJECTED
 *    └─────▶ SUPERSEDED      (a sibling was accepted for the same appointment — D-7)
 * </pre>
 *
 * <p>{@code ACCEPTED}, {@code REJECTED} and {@code SUPERSEDED} are terminal. That is what makes a second
 * "Accept" click a 409 instead of a second slot mutation (AC-CONC-12), and what lets the desk keep a
 * decided suggestion visible as history without any risk of acting on it twice.
 */
public enum SuggestionStatus {

    PENDING,
    ACCEPTED,
    REJECTED,
    SUPERSEDED;

    private static final StateMachine<SuggestionStatus> MACHINE = StateMachine
            .<SuggestionStatus>named("Suggestion")
            .allow(PENDING, ACCEPTED, REJECTED, SUPERSEDED)
            .build();

    /**
     * Returns {@code target} when the move is legal, otherwise throws
     * {@link com.slotmind.domain.exception.IllegalStateTransition} (AC-DOM-05).
     */
    public SuggestionStatus transitionTo(SuggestionStatus target) {
        return MACHINE.transition(this, target);
    }

    public boolean canReach(SuggestionStatus target) {
        return MACHINE.canTransition(this, target);
    }

    /** The legal destinations from this state; empty when this state is terminal. */
    public Set<SuggestionStatus> allowedTransitions() {
        return MACHINE.allowedFrom(this);
    }
}
