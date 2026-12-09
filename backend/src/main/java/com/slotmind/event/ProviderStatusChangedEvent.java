package com.slotmind.event;

import com.slotmind.domain.model.ProviderStatus;

import java.util.Objects;

/**
 * AC-AGT-02/04/05 — a clinician's status changed, published inside the write transaction that changed it.
 *
 * <p>The previous status travels with the event because a listener cannot read it afterwards (the row is
 * already updated) and because it makes the log line and the failure diagnosis honest: "PRV-001
 * AVAILABLE -> OFFLINE" says exactly why the loop ran. Only {@code OFFLINE} fans out (decision D-10);
 * {@code BUSY} is normal clinic load and must stay silent, which the listener decides — not the publisher —
 * so the event stays a plain statement of fact.
 */
public record ProviderStatusChangedEvent(String providerId, ProviderStatus previousStatus,
                                         ProviderStatus newStatus) {

    public ProviderStatusChangedEvent {
        Objects.requireNonNull(providerId, "providerId");
        Objects.requireNonNull(previousStatus, "previousStatus");
        Objects.requireNonNull(newStatus, "newStatus");
    }
}
