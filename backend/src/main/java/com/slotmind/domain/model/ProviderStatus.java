package com.slotmind.domain.model;

import java.util.Set;

/**
 * AC-DOM-03: clinician availability.
 *
 * <pre>
 * AVAILABLE ◀──▶ BUSY
 *     │  ▲
 *     ▼  │
 *   OFFLINE
 * </pre>
 *
 * <p>{@code BUSY} is a normal working state — the clinician is in another room, so they are still a
 * valid re-scheduling target (AC-ENG-06). {@code OFFLINE} is the only state that removes a provider
 * from consideration and the only transition that triggers the agentic loop (AC-AGT-05, decision
 * D-10). The step {@code OFFLINE -> AVAILABLE} is required so the demo can be replayed: an offline
 * clinician must be brought back to available before they can be busy again.
 */
public enum ProviderStatus {

    AVAILABLE,
    BUSY,
    OFFLINE;

    private static final StateMachine<ProviderStatus> MACHINE = StateMachine
            .<ProviderStatus>named("Provider")
            .allow(AVAILABLE, BUSY, OFFLINE)
            .allow(BUSY, AVAILABLE, OFFLINE)
            .allow(OFFLINE, AVAILABLE)
            .build();

    /**
     * Returns {@code target} when the move is legal, otherwise throws
     * {@link com.slotmind.domain.exception.IllegalStateTransition} (AC-DOM-05).
     */
    public ProviderStatus transitionTo(ProviderStatus target) {
        return MACHINE.transition(this, target);
    }

    public boolean canReach(ProviderStatus target) {
        return MACHINE.canTransition(this, target);
    }

    /** The legal destinations from this state; empty when this state is terminal. */
    public Set<ProviderStatus> allowedTransitions() {
        return MACHINE.allowedFrom(this);
    }
}
