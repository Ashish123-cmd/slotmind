package com.slotmind.web;

import com.slotmind.domain.exception.BookingRejectedException;
import com.slotmind.domain.exception.IllegalStateTransition;
import com.slotmind.domain.exception.ResourceNotFound;
import com.slotmind.domain.exception.SuggestionConflict;
import com.slotmind.web.dto.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * AC-FND-04 — turns every failure into the single {@link ApiError} envelope.
 *
 * <p>Rule that later prompts rely on: a {@code code} is added here only when some controller can
 * actually produce it, so the UI's error handling is always backed by a real path.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Unknown path — Boot 3.2+ raises this instead of falling through to the whitelabel page. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNoResource(NoResourceFoundException ex, HttpServletRequest request) {
        return envelope(HttpStatus.NOT_FOUND, "NOT_FOUND",
                "No endpoint " + request.getMethod() + " " + request.getRequestURI(), request);
    }

    /** {@code ?value=abc} for an {@code int}/{@code enum} parameter. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
                                                       HttpServletRequest request) {
        return envelope(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                "Parameter '" + ex.getName() + "' has an invalid value: " + ex.getValue(), request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParameter(MissingServletRequestParameterException ex,
                                                          HttpServletRequest request) {
        return envelope(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                "Required parameter '" + ex.getParameterName() + "' is missing", request);
    }

    /** Body that is absent, not JSON, or carries an unknown enum value. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(HttpMessageNotReadableException ex,
                                                         HttpServletRequest request) {
        return envelope(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                "Request body is missing or malformed", request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex,
                                                             HttpServletRequest request) {
        return envelope(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED",
                "Method " + ex.getMethod() + " is not supported for " + request.getRequestURI(), request);
    }

    /**
     * AC-DOM-13: the body parsed but is not a usable command (blank patient name, missing type/id).
     * Kept separate from {@link BookingRejectedException} so the desk UI can tell "fix the form" apart
     * from "the world moved, retry".
     */
    @ExceptionHandler(ValidationFailedException.class)
    public ResponseEntity<ApiError> handleValidationFailed(ValidationFailedException ex,
                                                           HttpServletRequest request) {
        return envelope(HttpStatus.BAD_REQUEST, ex.code(), ex.getMessage(), request);
    }

    /**
     * AC-DOM-06…09: the domain refused the booking and named the reason in {@code ex.code()}.
     *
     * <p>A slot that belongs to another clinician is a contradictory request, so it is a {@code 400};
     * an unavailable slot and an offline clinician are conflicts with the current state, so they are
     * {@code 409}. The code — not the status — is what the client branches on.
     */
    @ExceptionHandler(BookingRejectedException.class)
    public ResponseEntity<ApiError> handleBookingRejected(BookingRejectedException ex,
                                                          HttpServletRequest request) {
        HttpStatus status = BookingRejectedException.SLOT_PROVIDER_MISMATCH.equals(ex.code())
                ? HttpStatus.BAD_REQUEST
                : HttpStatus.CONFLICT;
        return envelope(status, ex.code(), ex.getMessage(), request);
    }

    /**
     * AC-API-01 / AC-FND-03: unknown provider or slot id returns 404 with the domain's code.
     */
    @ExceptionHandler(ResourceNotFound.class)
    public ResponseEntity<ApiError> handleResourceNotFound(ResourceNotFound ex, HttpServletRequest request) {
        return envelope(HttpStatus.NOT_FOUND, ex.code(), ex.getMessage(), request);
    }

    /**
     * AC-DOM-05: an illegal state transition returns 409 and leaves the entity unchanged.
     */
    @ExceptionHandler(IllegalStateTransition.class)
    public ResponseEntity<ApiError> handleIllegalStateTransition(IllegalStateTransition ex,
                                                                 HttpServletRequest request) {
        return envelope(HttpStatus.CONFLICT, ex.code(), ex.getMessage(), request);
    }

    @ExceptionHandler(SuggestionConflict.class)
    public ResponseEntity<ApiError> handleSuggestionConflict(SuggestionConflict ex,
                                                             HttpServletRequest request) {
        return envelope(HttpStatus.CONFLICT, ex.code(), ex.getMessage(), request);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> handleOptimisticLock(OptimisticLockingFailureException ex,
                                                         HttpServletRequest request) {
        return envelope(HttpStatus.CONFLICT, SuggestionConflict.SLOT_ALREADY_BOOKED,
                "The appointment slot was booked by another request; refresh and try again", request);
    }

    /**
     * Last line of defence: never leak a stack trace, a SQL string or an internal class name.
     * The detail goes to the log (with the path) so a failure is still diagnosable.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception while serving {} {}", request.getMethod(), request.getRequestURI(), ex);
        return envelope(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "An unexpected error occurred; the incident was logged", request);
    }

    private ResponseEntity<ApiError> envelope(HttpStatus status, String code, String message,
                                              HttpServletRequest request) {
        return ResponseEntity.status(status)
                .body(ApiError.of(status.value(), code, message, request.getRequestURI()));
    }
}
