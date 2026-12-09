package com.slotmind.repository;

import com.slotmind.domain.model.Appointment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Filtered reads (AC-DOM-12) are added in P-10, when their test exists. */
public interface AppointmentRepository extends JpaRepository<Appointment, String> {

    /** Used by {@code AppointmentService} to mint the next {@code APT-nnn} id (P-07). */
    Optional<Appointment> findTopByOrderByIdDesc();
}
