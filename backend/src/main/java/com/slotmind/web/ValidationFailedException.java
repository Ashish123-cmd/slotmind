package com.slotmind.web;

import java.util.Objects;

/**
 * AC-DOM-13 / AC-FND-04: the body was readable JSON but cannot be turned into a command.
 *
 * <p>Distinct from {@link com.slotmind.domain.exception.BookingRejectedException}, and the distinction
 * matters for the desk UI: a {@code 400 VALIDATION_FAILED} means "fix the form", a {@code 409} means "the
 * world moved under you, retry with fresh data". {@link #field()} names the offending body field so the
 * client can highlight it without parsing the sentence.
 */
public class ValidationFailedException extends RuntimeException {

    public static final String CODE = "VALIDATION_FAILED";

    private final String field;

    private ValidationFailedException(String field, String message) {
        super(message);
        this.field = field;
    }

    /** Builds e.g. {@code patientName must not be blank}. */
    public static ValidationFailedException of(String field, String requirement) {
        return new ValidationFailedException(Objects.requireNonNull(field, "field"),
                field + " " + Objects.requireNonNull(requirement, "requirement"));
    }

    /** Machine-readable code for the error envelope (AC-FND-04). */
    public String code() {
        return CODE;
    }

    /** The request field that was rejected, e.g. {@code patientName}. */
    public String field() {
        return field;
    }
}
