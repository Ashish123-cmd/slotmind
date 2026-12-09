package com.slotmind.agent;

import com.slotmind.domain.model.TriggerReason;

import java.util.List;
import java.util.Objects;

/**
 * Decision D-8 / Design Depth AGT-1 — the one thing both triggers produce.
 *
 * <p>An offline clinician fans out to N confirmed appointments; a cancelled slot is N = 1. The per
 * appointment work is identical, so both listeners collapse their event into {@code (reason, ids)} and
 * hand that to the same dispatcher. The reason is not decoration: it is persisted on the suggestion
 * (AC-AGT-04/06), it suppresses duplicate work (AC-AGT-07) and it selects the AI prompt (AC-AI-02).
 */
public record TriggerContext(TriggerReason reason, List<String> appointmentIds) {

    public TriggerContext {
        Objects.requireNonNull(reason, "triggerReason");
        appointmentIds = List.copyOf(appointmentIds == null ? List.of() : appointmentIds);
    }

    /** Nothing to do — a trigger with no affected appointment must never reach the executor. */
    public boolean isEmpty() {
        return appointmentIds.isEmpty();
    }
}
