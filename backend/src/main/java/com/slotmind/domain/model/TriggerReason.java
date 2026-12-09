package com.slotmind.domain.model;

/**
 * Why a suggestion exists (AC-AGT-04, AC-AGT-06, AC-AGT-13).
 *
 * <p>Two automated triggers feed one pipeline, plus the manual button:
 * {@code PROVIDER_OFFLINE} (a clinician went offline and their confirmed appointments need a new home),
 * {@code SLOT_CANCELLED} (a booked slot was cancelled), and {@code INITIAL} (the desk asked directly).
 * The reason is carried on the suggestion so the UI can badge it (AC-UI-02) and so the AI prompt can
 * change its instruction text (AC-AI-02).
 */
public enum TriggerReason {

    INITIAL,
    PROVIDER_OFFLINE,
    SLOT_CANCELLED
}
