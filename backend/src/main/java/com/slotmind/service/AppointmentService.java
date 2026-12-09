package com.slotmind.service;

import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.repository.AppointmentRepository;
import com.slotmind.repository.SlotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Booking an appointment (AC-DOM-10).
 *
 * <p>One transaction, two writes: the appointment is created {@code CONFIRMED} and the slot moves
 * {@code OPEN -> BOOKED} through its state machine. The slot is loaded through the repository, so it is
 * managed inside the transaction and dirty-checking flushes it; the test proves this by reading the
 * slot's incremented {@code version} back from the database.
 *
 * <p>The rejections ({@code SLOT_NOT_AVAILABLE}, {@code PROVIDER_OFFLINE}, {@code SLOT_PROVIDER_MISMATCH})
 * arrive with P-08 and their own failing tests; this prompt only proves the happy path.
 */
@Service
public class AppointmentService {

    private static final String ID_PREFIX = "APT-";

    private final AppointmentRepository appointmentRepository;
    private final SlotRepository slotRepository;

    public AppointmentService(AppointmentRepository appointmentRepository, SlotRepository slotRepository) {
        this.appointmentRepository = Objects.requireNonNull(appointmentRepository, "appointmentRepository");
        this.slotRepository = Objects.requireNonNull(slotRepository, "slotRepository");
    }

    /**
     * Books {@code slotId} for {@code patientName} and returns the confirmed appointment.
     *
     * <p>The clinician comes from the slot itself: a slot belongs to exactly one provider, so assigning
     * anything else would be an inconsistent row. The requested-provider check and its
     * {@code SLOT_PROVIDER_MISMATCH} rejection belong to P-08 (AC-DOM-09).
     */
    @Transactional
    public Appointment book(String patientName, AppointmentType appointmentType, String slotId) {
        Slot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new IllegalArgumentException("slot " + slotId + " does not exist"));

        slot.changeStatus(SlotStatus.BOOKED);

        Appointment appointment = new Appointment(
                nextAppointmentId(),
                patientName,
                appointmentType,
                AppointmentStatus.CONFIRMED,
                slot.getProvider(),
                slot,
                slot.getDurationMinutes(),
                LocalDateTime.now());

        return appointmentRepository.save(appointment);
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
