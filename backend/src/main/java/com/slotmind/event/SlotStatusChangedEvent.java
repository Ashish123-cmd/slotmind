package com.slotmind.event;

import com.slotmind.domain.model.SlotStatus;

import java.util.Objects;

/**
 * AC-AGT-06 — a slot's status changed, published inside the write transaction that changed it.
 *
 * <p>Only {@code CANCELLED} is interesting to the loop, and only when a live appointment sat on that
 * slot: cancelling an {@code OPEN} half-hour harms nobody. The listener re-reads the appointment from the
 * database instead of trusting the publisher, because the event says "this slot moved", not "these
 * patients are affected".
 */
public record SlotStatusChangedEvent(String slotId, SlotStatus previousStatus, SlotStatus newStatus) {

    public SlotStatusChangedEvent {
        Objects.requireNonNull(slotId, "slotId");
        Objects.requireNonNull(previousStatus, "previousStatus");
        Objects.requireNonNull(newStatus, "newStatus");
    }
}
