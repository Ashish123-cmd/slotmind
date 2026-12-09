package com.slotmind.domain.exception;

import java.util.Objects;

/**
 * AC-API-01 / AC-FND-03: something was addressed by an id that does not exist.
 *
 * <p>Separate from {@link BookingRejectedException} because it answers a different question — "is there
 * such a thing?" rather than "may this happen?" — and because a {@code 404} must never be dressed up as a
 * conflict: a UI that retries on 409 would retry forever on a typo.
 */
public class ResourceNotFound extends RuntimeException {

    public static final String PROVIDER_NOT_FOUND = "PROVIDER_NOT_FOUND";
    public static final String SLOT_NOT_FOUND = "SLOT_NOT_FOUND";
    public static final String APPOINTMENT_NOT_FOUND = "APPOINTMENT_NOT_FOUND";
    public static final String SUGGESTION_NOT_FOUND = "SUGGESTION_NOT_FOUND";

    private final String code;

    private ResourceNotFound(String code, String message) {
        super(message);
        this.code = Objects.requireNonNull(code, "code");
    }

    /** AC-API-01: {@code PATCH /providers/{id}/status} with an id that is not in the clinic. */
    public static ResourceNotFound provider(String providerId) {
        return new ResourceNotFound(PROVIDER_NOT_FOUND, "No provider with id " + providerId);
    }

    /** AC-FND-03: {@code PATCH /slots/{id}/status}, booking and accept all address slots by id. */
    public static ResourceNotFound slot(String slotId) {
        return new ResourceNotFound(SLOT_NOT_FOUND, "No slot with id " + slotId);
    }

    public static ResourceNotFound appointment(String appointmentId) {
        return new ResourceNotFound(APPOINTMENT_NOT_FOUND, "No appointment with id " + appointmentId);
    }

    public static ResourceNotFound suggestion(String suggestionId) {
        return new ResourceNotFound(SUGGESTION_NOT_FOUND, "No suggestion with id " + suggestionId);
    }

    /** Machine-readable code for the error envelope (AC-FND-04). */
    public String code() {
        return code;
    }
}
