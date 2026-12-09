package com.slotmind.web.dto;

import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;

import java.time.LocalDateTime;

/**
 * AC-API-06 — the booking response: a DTO, with the linked aggregates rendered as ids only.
 *
 * <p>Returning the {@link Appointment} entity instead would serialise whatever Hibernate happens to hold,
 * including a lazy proxy the JSON mapper would either blow up on ({@code open-in-view: false}) or fill
 * with the whole provider and slot — the classic "leak the persistence model" mistake. Two ids are all
 * the desk needs, because it already holds the provider and slot panels.
 *
 * <p>The entity is mapped right after the service call, inside the same request but outside the
 * transaction: every field read here is already loaded, so no lazy load is triggered.
 */
public record AppointmentResponse(String id, String patientName, AppointmentType appointmentType,
                                  AppointmentStatus status, String providerId, String slotId,
                                  int durationMinutes, LocalDateTime createdAt) {

    public static AppointmentResponse from(Appointment appointment) {
        return new AppointmentResponse(
                appointment.getId(),
                appointment.getPatientName(),
                appointment.getAppointmentType(),
                appointment.getStatus(),
                appointment.getProvider().getId(),
                appointment.getSlot().getId(),
                appointment.getDurationMinutes(),
                appointment.getCreatedAt());
    }
}
