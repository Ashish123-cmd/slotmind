package com.slotmind.web.dto;

import com.slotmind.domain.model.AppointmentType;
import com.slotmind.web.ValidationFailedException;

/**
 * AC-DOM-13 — the body of {@code POST /appointments}, and the only place a booking command is validated.
 *
 * <p><strong>Why not Bean Validation.</strong> {@code @NotBlank}/{@code @NotNull} would mean adding
 * {@code spring-boot-starter-validation}, and this sprint's rules forbid new dependencies for three
 * one-line rules. Validating here keeps the messages and the {@code VALIDATION_FAILED} code under our
 * control (AC-FND-04) and keeps the rules next to the fields they describe. If the request grows past a
 * handful of rules, a bean-validation starter becomes the better trade.
 *
 * <p><strong>Why an explicit {@code validated()} call.</strong> A compact constructor that throws would
 * fire during Jackson deserialisation and surface as a 500 instead of a 400. Deserialisation therefore
 * stays permissive and the controller asks for a validated copy; the returned instance is normalised
 * (the patient's name is trimmed) so {@code " Ada"} and {@code "Ada"} can never become two patients.
 *
 * <p>An <em>unknown</em> appointment type never reaches this class: Jackson cannot map the token, the body
 * fails to deserialise, and {@code GlobalExceptionHandler} answers {@code 400 VALIDATION_FAILED} from
 * {@code HttpMessageNotReadableException}. A <em>missing</em> type arrives here as {@code null}.
 */
public record BookingRequest(String patientName, AppointmentType appointmentType,
                             String providerId, String slotId) {

    /**
     * Returns a validated, normalised copy of this request.
     *
     * @throws ValidationFailedException naming the first field that cannot be accepted
     */
    public BookingRequest validated() {
        if (patientName == null || patientName.isBlank()) {
            throw ValidationFailedException.of("patientName", "must not be blank");
        }
        if (appointmentType == null) {
            throw ValidationFailedException.of("appointmentType",
                    "is required and must be one of ROUTINE, URGENT, FOLLOW_UP");
        }
        if (providerId == null || providerId.isBlank()) {
            throw ValidationFailedException.of("providerId", "is required");
        }
        if (slotId == null || slotId.isBlank()) {
            throw ValidationFailedException.of("slotId", "is required");
        }
        return new BookingRequest(patientName.trim(), appointmentType, providerId, slotId);
    }
}
