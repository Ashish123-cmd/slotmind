package com.slotmind.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * A patient's booking (table {@code appointments}, Addendum A).
 *
 * <p>{@code provider} is the clinician currently holding the appointment and {@code slot} is the booked
 * half hour; both are lazy so reading a list never explodes into a lazy-load storm (AC-API-06 exposes
 * ids only). Status changes go through the state machine (AC-DOM-01), which is what makes
 * "accept frees the old slot" (AC-CONC-01) an ordered pair of legal moves rather than free-form field
 * assignment.
 */
@Entity
@Table(name = "appointments")
public class Appointment {

    @Id
    @Column(name = "id", length = 16, nullable = false)
    private String id;

    @Column(name = "patient_name", length = 100, nullable = false)
    private String patientName;

    @Enumerated(EnumType.STRING)
    @Column(name = "appointment_type", length = 16, nullable = false)
    private AppointmentType appointmentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 32, nullable = false)
    private AppointmentStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_id", nullable = false)
    private Provider provider;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "slot_id", nullable = false)
    private Slot slot;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected Appointment() {
        // for JPA
    }

    public Appointment(String id, String patientName, AppointmentType appointmentType,
                       AppointmentStatus status, Provider provider, Slot slot,
                       int durationMinutes, LocalDateTime createdAt) {
        this.id = Objects.requireNonNull(id, "appointment id");
        this.patientName = Objects.requireNonNull(patientName, "patient name");
        this.appointmentType = Objects.requireNonNull(appointmentType, "appointment type");
        this.status = Objects.requireNonNull(status, "appointment status");
        this.provider = Objects.requireNonNull(provider, "appointment provider");
        this.slot = Objects.requireNonNull(slot, "appointment slot");
        this.durationMinutes = durationMinutes;
        this.createdAt = Objects.requireNonNull(createdAt, "appointment createdAt");
    }

    /** AC-DOM-01 / AC-DOM-05: the only way to move an appointment's status. */
    public void changeStatus(AppointmentStatus target) {
        this.status = this.status.transitionTo(target);
    }

    public void rescheduleTo(Provider provider, Slot slot) {
        Provider nextProvider = Objects.requireNonNull(provider, "appointment provider");
        Slot nextSlot = Objects.requireNonNull(slot, "appointment slot");
        AppointmentStatus nextStatus = status.transitionTo(AppointmentStatus.RESCHEDULED);
        this.provider = nextProvider;
        this.slot = nextSlot;
        this.status = nextStatus;
    }

    public boolean isConfirmed() {
        return status == AppointmentStatus.CONFIRMED;
    }

    public String getId() {
        return id;
    }

    public String getPatientName() {
        return patientName;
    }

    public AppointmentType getAppointmentType() {
        return appointmentType;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public Provider getProvider() {
        return provider;
    }

    public Slot getSlot() {
        return slot;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public String toString() {
        return "Appointment[" + id + " " + patientName + " " + appointmentType + " " + status + "]";
    }
}
