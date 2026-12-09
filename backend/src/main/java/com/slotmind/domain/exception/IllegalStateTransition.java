package com.slotmind.domain.exception;

/**
 * AC-DOM-05: an aggregate was asked to make a move its state machine does not allow
 * (for example {@code COMPLETED -> RESCHEDULE_PENDING}).
 *
 * <p>The API maps this to {@code 409} with the machine-readable code
 * {@value #CODE}. The aggregate is left untouched, because callers only ever assign the result of a
 * transition after it returns — so a rejected move cannot half-apply.
 */
public class IllegalStateTransition extends RuntimeException {

    public static final String CODE = "ILLEGAL_STATE_TRANSITION";

    private final String aggregate;
    private final Enum<?> from;
    private final Enum<?> to;

    public IllegalStateTransition(String aggregate, Enum<?> from, Enum<?> to) {
        super(aggregate + " cannot transition from " + from + " to " + to);
        this.aggregate = aggregate;
        this.from = from;
        this.to = to;
    }

    /** Machine-readable code for the error envelope (AC-FND-04). */
    public String code() {
        return CODE;
    }

    /** The aggregate whose machine rejected the move, e.g. {@code Appointment}. */
    public String aggregate() {
        return aggregate;
    }

    public Enum<?> from() {
        return from;
    }

    public Enum<?> to() {
        return to;
    }
}
