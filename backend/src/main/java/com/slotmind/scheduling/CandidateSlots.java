package com.slotmind.scheduling;

import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Pure domain boundary for determining whether a slot can host an appointment. */
public final class CandidateSlots {

    private final LocalDateTime now;
    private final Appointment appointment;
    private final List<Slot> world;

    public CandidateSlots(Appointment appointment, List<Slot> world) {
        this(appointment, world, LocalDateTime.now());
    }

    public CandidateSlots(Appointment appointment, List<Slot> world, LocalDateTime now) {
        this.appointment = Objects.requireNonNull(appointment, "appointment");
        this.world = List.copyOf(world == null ? List.of() : world);
        this.now = Objects.requireNonNull(now, "now");
    }

    public List<Slot> candidates() {
        return filter(appointment, world, now);
    }

    public List<Slot> filter() {
        return candidates();
    }

    public List<Slot> getCandidates() {
        return candidates();
    }

    public static List<Slot> filter(Appointment appointment, List<Slot> slots) {
        return filter(appointment, slots, LocalDateTime.now());
    }

    public static List<Slot> filter(Appointment appointment, List<Slot> slots, LocalDateTime now) {
        Objects.requireNonNull(appointment, "appointment");
        Objects.requireNonNull(now, "now");

        return (slots == null ? List.<Slot>of() : slots).stream()
                .filter(slot -> slot.getStatus() == SlotStatus.OPEN)
                .filter(slot -> slot.getStartTime().isAfter(now))
                .filter(slot -> !slot.getId().equals(appointment.getSlot().getId()))
                .filter(slot -> slot.getDurationMinutes() >= appointment.getDurationMinutes())
                .filter(slot -> slot.getProvider() != null
                        && slot.getProvider().getStatus() != ProviderStatus.OFFLINE)
                .sorted(Comparator
                        .comparing(Slot::getStartTime)
                        .thenComparing(Slot::getId))
                .toList();
    }

    public static List<Slot> forAppointment(Appointment appointment, List<Slot> slots) {
        return filter(appointment, slots);
    }
}
