package com.slotmind.domain.exception;

import com.slotmind.domain.model.SlotStatus;

import java.util.Objects;

/**
 * AC-DOM-06…09: the domain refuses a booking, and says exactly why in a machine-readable {@link #code()}.
 *
 * <p>One class instead of three siblings because the caller only ever needs the code: the web layer maps
 * {@link #SLOT_NOT_AVAILABLE} and {@link #PROVIDER_OFFLINE} to {@code 409} and
 * {@link #SLOT_PROVIDER_MISMATCH} to {@code 400} (the request itself is contradictory), and the desk UI
 * branches on the code rather than on the human sentence. The codes are the AC identifiers verbatim, so a
 * test and its criterion cannot drift apart.
 *
 * <p>Nothing is mutated before a rejection is thrown — the booking checks run first and the state change
 * happens last — so the aggregate and the database are untouched, which is what "no row is created on
 * rejection" means.
 */
public class BookingRejectedException extends RuntimeException {

    /** The slot is not {@code OPEN} any more (already booked, or cancelled). */
    public static final String SLOT_NOT_AVAILABLE = "SLOT_NOT_AVAILABLE";

    /** The requested clinician is {@code OFFLINE} — decision D-9: never book a patient onto them. */
    public static final String PROVIDER_OFFLINE = "PROVIDER_OFFLINE";

    /** The slot belongs to a different clinician than the one requested. */
    public static final String SLOT_PROVIDER_MISMATCH = "SLOT_PROVIDER_MISMATCH";

    private final String code;

    private BookingRejectedException(String code, String message) {
        super(message);
        this.code = Objects.requireNonNull(code, "code");
    }

    /** AC-DOM-06 / AC-DOM-07: the status is included because booked and cancelled read very differently. */
    public static BookingRejectedException slotNotAvailable(String slotId, SlotStatus status) {
        return new BookingRejectedException(SLOT_NOT_AVAILABLE,
                "Slot " + slotId + " cannot be booked because it is " + status);
    }

    /** AC-DOM-08 / D-9: the clinician is out, so a booking would create the problem SlotMind exists to fix. */
    public static BookingRejectedException providerOffline(String providerId) {
        return new BookingRejectedException(PROVIDER_OFFLINE,
                "Provider " + providerId + " is OFFLINE and cannot take a booking");
    }

    /** AC-DOM-09: both ids are named, so a coordinator can see which side of the request was wrong. */
    public static BookingRejectedException slotProviderMismatch(String slotId, String slotProviderId,
                                                                String requestedProviderId) {
        return new BookingRejectedException(SLOT_PROVIDER_MISMATCH,
                "Slot " + slotId + " belongs to provider " + slotProviderId
                        + ", not to the requested provider " + requestedProviderId);
    }

    /** Machine-readable code for the error envelope (AC-FND-04). */
    public String code() {
        return code;
    }
}
