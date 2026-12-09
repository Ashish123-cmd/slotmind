package com.slotmind.scheduling;

import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.TriggerReason;

import java.util.List;
import java.util.Objects;

/** Immutable snapshot supplied to every scheduling strategy. */
public final class RescheduleRequest {

    private final String appointmentId;
    private final String patientName;
    private final AppointmentType appointmentType;
    private final int durationMinutes;
    private final Provider currentProvider;
    private final Slot currentSlot;
    private final TriggerReason triggerReason;
    private final List<Slot> candidateSlots;
    private final List<Provider> providerRoster;

    public RescheduleRequest(Appointment appointment, TriggerReason triggerReason,
                             List<Slot> candidateSlots, List<Provider> providerRoster) {
        this(appointment.getId(), appointment.getPatientName(), appointment.getAppointmentType(),
                appointment.getDurationMinutes(), appointment.getProvider(), appointment.getSlot(),
                triggerReason, candidateSlots, providerRoster);
    }

    public RescheduleRequest(String appointmentId, String patientName, AppointmentType appointmentType,
                             int durationMinutes, Provider currentProvider, Slot currentSlot,
                             TriggerReason triggerReason, List<Slot> candidateSlots,
                             List<Provider> providerRoster) {
        this.appointmentId = Objects.requireNonNull(appointmentId, "appointmentId");
        this.patientName = Objects.requireNonNull(patientName, "patientName");
        this.appointmentType = Objects.requireNonNull(appointmentType, "appointmentType");
        this.durationMinutes = durationMinutes;
        this.currentProvider = Objects.requireNonNull(currentProvider, "currentProvider");
        this.currentSlot = Objects.requireNonNull(currentSlot, "currentSlot");
        this.triggerReason = Objects.requireNonNull(triggerReason, "triggerReason");
        this.candidateSlots = List.copyOf(candidateSlots == null ? List.of() : candidateSlots);
        this.providerRoster = List.copyOf(providerRoster == null ? List.of() : providerRoster);
    }

    public String getAppointmentId() { return appointmentId; }
    public String getId() { return appointmentId; }
    public String getCurrentProviderId() { return currentProvider.getId(); }
    public String getCurrentSlotId() { return currentSlot.getId(); }
    public String getPatientName() { return patientName; }
    public AppointmentType getAppointmentType() { return appointmentType; }
    public AppointmentType getType() { return appointmentType; }
    public int getDurationMinutes() { return durationMinutes; }
    public Provider getCurrentProvider() { return currentProvider; }
    public Slot getCurrentSlot() { return currentSlot; }
    public TriggerReason getTriggerReason() { return triggerReason; }
    public List<Slot> getCandidateSlots() { return candidateSlots; }
    public List<Slot> getCandidates() { return candidateSlots; }
    public List<Provider> getProviderRoster() { return providerRoster; }
    public List<Provider> getProviders() { return providerRoster; }
    public String appointmentId() { return appointmentId; }
    public String patientName() { return patientName; }
    public AppointmentType appointmentType() { return appointmentType; }
    public int durationMinutes() { return durationMinutes; }
    public Provider currentProvider() { return currentProvider; }
    public Slot currentSlot() { return currentSlot; }
    public TriggerReason triggerReason() { return triggerReason; }
    public List<Slot> candidateSlots() { return candidateSlots; }
    public List<Provider> providerRoster() { return providerRoster; }
}
