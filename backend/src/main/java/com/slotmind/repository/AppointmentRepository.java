package com.slotmind.repository;

import com.slotmind.domain.model.Appointment;
import org.springframework.data.jpa.repository.JpaRepository;

/** Filtered reads (AC-DOM-12) are added in P-10, when their test exists. */
public interface AppointmentRepository extends JpaRepository<Appointment, String> {
}
