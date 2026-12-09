package com.slotmind.domain.exception;

import java.util.Objects;

public class SuggestionConflict extends RuntimeException {

    public static final String SUGGESTION_NOT_PENDING = "SUGGESTION_NOT_PENDING";
    public static final String SLOT_ALREADY_BOOKED = "SLOT_ALREADY_BOOKED";
    public static final String NOTHING_TO_ACCEPT = "NOTHING_TO_ACCEPT";
    public static final String APPOINTMENT_NOT_PENDING = "APPOINTMENT_NOT_PENDING";
    public static final String NO_CANDIDATE = "NO_CANDIDATE";

    private final String code;

    public SuggestionConflict(String code, String message) {
        super(message);
        this.code = Objects.requireNonNull(code, "code");
    }

    public String code() {
        return code;
    }
}
