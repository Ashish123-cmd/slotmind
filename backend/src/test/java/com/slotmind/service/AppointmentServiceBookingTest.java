package com.slotmind.service;

import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * P-07 — AC-DOM-10: booking an {@code OPEN} slot creates a {@code CONFIRMED} appointment **and** flips
 * the slot to {@code BOOKED}, both inside one transaction.
 *
 * <p>Assertions read through {@link JdbcTemplate} rather than through the returned entity: the point is
 * that both rows were committed, not that an object in memory looks right. The state check also reads
 * the slot's {@code version}, which only moves if Hibernate actually issued the {@code UPDATE}.
 *
 * <p>Uses the Addendum A pair the brief points at — {@code PRV-004} (GENERAL, AVAILABLE) and its open
 * slot {@code SLT-005} — so the test books real demo data, not a synthetic world. The clinician is passed
 * explicitly because booking carries the <em>requested</em> provider (P-08 rejects a slot that belongs to
 * someone else, AC-DOM-09); here the request and the slot agree, which is the happy path.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("AC-DOM-10 booking an open slot")
class AppointmentServiceBookingTest {

    private static final String PATIENT = "Nina Alvarez";

    @Autowired
    private AppointmentService appointmentService;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("AC-DOM-10 booking an open slot confirms the appointment and books the slot in one transaction")
    void bookingOpenSlotConfirmsAppointmentAndBooksSlot() {
        assertThat(text("select status from slots where id = 'SLT-005'")).isEqualTo("OPEN");

        Appointment booked = appointmentService.book(PATIENT, AppointmentType.ROUTINE, "PRV-004", "SLT-005");

        assertThat(booked.getId()).isEqualTo("APT-005");
        assertThat(booked.getPatientName()).isEqualTo(PATIENT);
        assertThat(booked.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);

        assertThat(text("select status from appointments where id = 'APT-005'")).isEqualTo("CONFIRMED");
        assertThat(text("select patient_name from appointments where id = 'APT-005'")).isEqualTo(PATIENT);
        assertThat(text("select appointment_type from appointments where id = 'APT-005'")).isEqualTo("ROUTINE");
        assertThat(text("select slot_id from appointments where id = 'APT-005'")).isEqualTo("SLT-005");
        assertThat(text("select provider_id from appointments where id = 'APT-005'")).isEqualTo("PRV-004");

        assertThat(text("select status from slots where id = 'SLT-005'")).isEqualTo("BOOKED");
        assertThat(jdbc.queryForObject("select version from slots where id = 'SLT-005'", Long.class))
                .isEqualTo(1L);

        assertThat(text("select status from slots where id = 'SLT-004'")).isEqualTo("OPEN");
        assertThat(count("appointments")).isEqualTo(5);
    }

    private String text(String sql) {
        return jdbc.queryForObject(sql, String.class);
    }

    private Integer count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }
}
