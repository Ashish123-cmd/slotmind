package com.slotmind.domain.model;

/**
 * The kind of visit, which carries urgency (Addendum A: ROUTINE, URGENT, FOLLOW_UP).
 *
 * <p>Urgency is one of the inputs the AI prompt must state (AC-AI-01) — an URGENT appointment is the
 * reason the desk would rather move a patient to a different clinician than delay them.
 */
public enum AppointmentType {

    ROUTINE,
    URGENT,
    FOLLOW_UP
}
