package com.slotmind.service;

import com.slotmind.domain.exception.BookingRejectedException;
import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.repository.AppointmentRepository;
import com.slotmind.repository.ProviderRepository;
import com.slotmind.repository.SlotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Booking an appointment (AC-DOM-10) and refusing the four impossible requests (AC-DOM-06…09).
 *
 * <p>One transaction, two writes: the appointment is created {@code CONFIRMED} and the slot moves
 * {@code OPEN -> BOOKED} through its state machine. The slot is loaded through the repository, so it is
 * managed inside the transaction and dirty-checking flushes it; the test proves this by reading the
 * slot's incremented {@code version} back from the database.
 *
 * <p>Every guard runs <em>before</em> the first mutation, so a rejected booking cannot leave a half-written
 * world behind: no appointment row, and the slot keeps both its status and its {@code @Version}.
 */
@Service
public class AppointmentService {

    private static final String ID_PREFIX = "APT-";

    private final AppointmentRepository appointmentRepository;
    private final SlotRepository slotRepository;
    private final ProviderRepository providerRepository;

    public AppointmentService(AppointmentRepository appointmentRepository, SlotRepository slotRepository,
                              ProviderRepository providerRepository) {
        this.appointmentRepository = Objects.requireNonNull(appointmentRepository, "appointmentRepository");
        this.slotRepository = Objects.requireNonNull(slotRepository, "slotRepository");
        this.providerRepository = Objects.requireNonNull(providerRepository, "providerRepository");
    }

    /**
     * Books {@code slotId} for {@code patientName} with the requested clinician {@code providerId}.
     *
     * <p>The requested provider is part of the contract, not inferred from the slot: the brief allows a
     * coordinator to name the clinician they want, and naming the wrong one must be reported
     * ({@code SLOT_PROVIDER_MISMATCH}) instead of silently booking the slot's owner.
     *
     * <p>Checks run in a deliberate order, cheapest and most specific first: the request must be
     * internally consistent (the slot really belongs to that clinician), then the clinician must be at
     * work, then the slot must still be free. Whichever guard fires first names the reason, so a request
     * that breaks two rules always reports the same one.
     *
     * @throws BookingRejectedException {@code SLOT_PROVIDER_MISMATCH} (400), {@code PROVIDER_OFFLINE} or
     *                                  {@code SLOT_NOT_AVAILABLE} (409)
     */
    @Transactional
    public Appointment book(String patientName, AppointmentType appointmentType,
                            String providerId, String slotId) {
        Provider provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new IllegalArgumentException("provider " + providerId + " does not exist"));
        Slot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new IllegalArgumentException("slot " + slotId + " does not exist"));

        String slotProviderId = slot.getProvider().getId();
        if (!provider.getId().equals(slotProviderId)) {
            throw BookingRejectedException.slotProviderMismatch(slotId, slotProviderId, providerId);
        }
        if (provider.isOffline()) {
            throw BookingRejectedException.providerOffline(providerId);
        }
        if (!slot.isOpen()) {
            throw BookingRejectedException.slotNotAvailable(slotId, slot.getStatus());
        }

        slot.changeStatus(SlotStatus.BOOKED);

        Appointment appointment = new Appointment(
                nextAppointmentId(),
                patientName,
                appointmentType,
                AppointmentStatus.CONFIRMED,
                provider,
                slot,
                slot.getDurationMinutes(),
                LocalDateTime.now());

        return appointmentRepository.save(appointment);
    }

    /**
     * AC-DOM-12 — the read side of the booking aggregate: filter by status, then optionally narrow by
     * clinician and type. All three are optional and compose, because the desk asks "what is pending?"
     * (status only), "what is pending for Dr. Chen?" and "what is pending and urgent?" with one endpoint.
     *
     * <p>A blank {@code providerId} (an empty query parameter) means "no filter", not "no rows" — the
     * former is what a browser sends for an untouched dropdown.
     *
     * <p>Read-only and short-lived on purpose: the query fetches the linked clinician and slot, and the
     * caller maps them to ids afterwards (AC-API-06).
     */
    @Transactional(readOnly = true)
    public List<Appointment> find(AppointmentStatus status, String providerId, AppointmentType type) {
        return appointmentRepository.search(status, blankToNull(providerId), type);
    }

    private static String blankToNull(String providerId) {
        return providerId == null || providerId.isBlank() ? null : providerId.trim();
    }

    /**
     * Mints the next {@code APT-nnn} id, continuing the Addendum A series ({@code APT-004} -> {@code APT-005}).
     *
     * <p>Ids are assigned rather than generated because the seed already owns the first four. The
     * three-digit width is what makes the lexicographic "max id" correct, and the clinic's daily volume
     * is nowhere near 999; if SlotMind ever needed more, the id would move to a sequence instead.
     */
    private String nextAppointmentId() {
        return appointmentRepository.findTopByOrderByIdDesc()
                .map(Appointment::getId)
                .map(AppointmentService::increment)
                .orElse(ID_PREFIX + "001");
    }

    private static String increment(String lastId) {
        int sequence = Integer.parseInt(lastId.substring(ID_PREFIX.length())) + 1;
        return ID_PREFIX + "%03d".formatted(sequence);
    }
}
