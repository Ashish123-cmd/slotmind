package com.slotmind.support;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Objects;

import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.domain.model.Specialty;

/**
 * P-04 — AC-FND-02: the single place where test-specific rows are created.
 *
 * <p><strong>Why this exists.</strong> {@code data.sql} is Addendum A and is never edited for a test:
 * the demo must always start from the same 5 providers, 6 slots and 4 appointments. Anything else —
 * an extra clinician of the same specialty, a second open slot on one provider, a {@code CANCELLED}
 * slot, a {@code RESCHEDULED} appointment — is built here instead, so production data stays clean and
 * every test states its own world explicitly.
 *
 * <p><strong>Why JDBC.</strong> The entities and repositories only arrive in P-06, but P-05…P-07 need
 * fixtures already. These inserts target the same tables Hibernate will later map, so the builder keeps
 * working unchanged once entities exist: tests read the rows back through whichever layer the prompt
 * owns (JDBC today, repositories from P-06) and the fixture never depends on entity cascades that could
 * quietly change a row it did not intend to touch.
 *
 * <p><strong>Every fixture is additive.</strong> Nothing here updates or deletes an Addendum A row —
 * use it to <em>add</em> a world. Tests that share one H2 instance should therefore either run in a
 * rolled-back transaction ({@code @DataJpaTest} does this by default) or use ids they own.
 *
 * <p><strong>Usage.</strong> Inject {@code JdbcTemplate} and chain:
 * <pre>{@code
 * TestData fixtures = TestData.using(jdbc);
 * fixtures.provider("PRV-900").name("Dr. Fixture Fowler").general().available().save();
 * fixtures.slot("SLT-901").provider("PRV-900").startTime(now.plusHours(2)).open().save();
 * fixtures.appointment("APT-900").patient("Fixture Patient").routine()
 *         .provider("PRV-900").slot("SLT-901").confirmed().save();
 * }</pre>
 *
 * <p>Status and type words are spelled by the fluent shortcuts ({@code open()}, {@code offline()},
 * {@code urgent()}…), so a typo cannot silently produce a row that no production query will ever match.
 */
public final class TestData {

    private final JdbcTemplate jdbc;

    private TestData(JdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    }

    public static TestData using(JdbcTemplate jdbc) {
        return new TestData(jdbc);
    }

    /** Starts a new provider fixture; {@code id} must not collide with PRV-001…PRV-005. */
    public ProviderFixture provider(String id) {
        return new ProviderFixture(id);
    }

    /** Starts a new slot fixture; a slot cannot be saved without a provider and a start time. */
    public SlotFixture slot(String id) {
        return new SlotFixture(id);
    }

    /** Starts a new appointment fixture; it cannot be saved without a provider and a slot. */
    public AppointmentFixture appointment(String id) {
        return new AppointmentFixture(id);
    }

    private void insertProvider(String id, String name, String specialty, String status) {
        int rows = jdbc.update(
                "insert into providers (id, name, specialty, status) values (?, ?, ?, ?)",
                id, name, specialty, status);
        requireOneRow(rows, "provider " + id);
    }

    private void insertSlot(String id, String providerId, LocalDateTime startTime, int durationMinutes, String status) {
        int rows = jdbc.update(
                "insert into slots (id, provider_id, start_time, duration_minutes, status, version) "
                        + "values (?, ?, ?, ?, ?, 0)",
                id, providerId, Timestamp.valueOf(startTime), durationMinutes, status);
        requireOneRow(rows, "slot " + id);
    }

    private void insertAppointment(String id, String patientName, String appointmentType, String status,
                                   String providerId, String slotId, int durationMinutes) {
        int rows = jdbc.update(
                "insert into appointments (id, patient_name, appointment_type, status, provider_id, slot_id, "
                        + "duration_minutes, created_at) values (?, ?, ?, ?, ?, ?, ?, ?)",
                id, patientName, appointmentType, status, providerId, slotId, durationMinutes,
                Timestamp.valueOf(LocalDateTime.now()));
        requireOneRow(rows, "appointment " + id);
    }

    private static void requireOneRow(int rows, String what) {
        if (rows != 1) {
            throw new IllegalStateException("expected to insert exactly one " + what + " but inserted " + rows);
        }
    }

    static String requireText(String value, String what) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(what + " must not be blank");
        }
        return value;
    }

    /** A clinician row. Defaults: {@code GENERAL} specialty, {@code AVAILABLE} status. */
    public final class ProviderFixture {

        private final String id;
        private String name;
        private String specialty = "GENERAL";
        private String status = "AVAILABLE";

        private ProviderFixture(String id) {
            this.id = requireText(id, "provider id");
            this.name = "Dr. Fixture " + id;
        }

        public ProviderFixture name(String name) {
            this.name = requireText(name, "provider name");
            return this;
        }

        public ProviderFixture general() {
            return specialty(Specialty.GENERAL);
        }

        public ProviderFixture specialist() {
            return specialty(Specialty.SPECIALIST);
        }

        public ProviderFixture pediatric() {
            return specialty(Specialty.PEDIATRIC);
        }

        /** Typed overload (P-06) — prefer it over the raw string so a specialty cannot be misspelt. */
        public ProviderFixture specialty(Specialty specialty) {
            return specialty(Objects.requireNonNull(specialty, "provider specialty").name());
        }

        public ProviderFixture specialty(String specialty) {
            this.specialty = requireText(specialty, "provider specialty");
            return this;
        }

        public ProviderFixture available() {
            return status(ProviderStatus.AVAILABLE);
        }

        public ProviderFixture busy() {
            return status(ProviderStatus.BUSY);
        }

        public ProviderFixture offline() {
            return status(ProviderStatus.OFFLINE);
        }

        /** Typed overload (P-05) — prefer it over the raw string so a status cannot be misspelt. */
        public ProviderFixture status(ProviderStatus status) {
            return status(Objects.requireNonNull(status, "provider status").name());
        }

        public ProviderFixture status(String status) {
            this.status = requireText(status, "provider status");
            return this;
        }

        /** Writes the row and returns its id, so it can be chained straight into a slot fixture. */
        public String save() {
            insertProvider(id, name, specialty, status);
            return id;
        }
    }

    /** A slot row. Defaults: 30 minutes, {@code OPEN}; a provider and a start time are mandatory. */
    public final class SlotFixture {

        private final String id;
        private String providerId;
        private LocalDateTime startTime;
        private int durationMinutes = 30;
        private String status = "OPEN";

        private SlotFixture(String id) {
            this.id = requireText(id, "slot id");
        }

        public SlotFixture provider(String providerId) {
            this.providerId = requireText(providerId, "slot provider id");
            return this;
        }

        public SlotFixture startTime(LocalDateTime startTime) {
            this.startTime = Objects.requireNonNull(startTime, "slot start time");
            return this;
        }

        public SlotFixture durationMinutes(int durationMinutes) {
            if (durationMinutes <= 0) {
                throw new IllegalArgumentException("slot duration must be positive but was " + durationMinutes);
            }
            this.durationMinutes = durationMinutes;
            return this;
        }

        public SlotFixture open() {
            return status(SlotStatus.OPEN);
        }

        public SlotFixture booked() {
            return status(SlotStatus.BOOKED);
        }

        public SlotFixture cancelled() {
            return status(SlotStatus.CANCELLED);
        }

        /** Typed overload (P-05) — prefer it over the raw string so a status cannot be misspelt. */
        public SlotFixture status(SlotStatus status) {
            return status(Objects.requireNonNull(status, "slot status").name());
        }

        public SlotFixture status(String status) {
            this.status = requireText(status, "slot status");
            return this;
        }

        public String save() {
            if (providerId == null) {
                throw new IllegalStateException(
                        "slot " + id + " needs a provider - call provider(...) first");
            }
            if (startTime == null) {
                throw new IllegalStateException(
                        "slot " + id + " needs a startTime - call startTime(...) first");
            }
            insertSlot(id, providerId, startTime, durationMinutes, status);
            return id;
        }
    }

    /**
     * An appointment row. Defaults: 30 minutes, {@code ROUTINE} type, {@code CONFIRMED} status;
     * a provider and a slot are mandatory.
     */
    public final class AppointmentFixture {

        private final String id;
        private String patientName = "Fixture Patient";
        private String appointmentType = "ROUTINE";
        private String status = "CONFIRMED";
        private String providerId;
        private String slotId;
        private int durationMinutes = 30;

        private AppointmentFixture(String id) {
            this.id = requireText(id, "appointment id");
        }

        public AppointmentFixture patient(String patientName) {
            this.patientName = requireText(patientName, "appointment patient name");
            return this;
        }

        public AppointmentFixture routine() {
            return type(AppointmentType.ROUTINE);
        }

        public AppointmentFixture urgent() {
            return type(AppointmentType.URGENT);
        }

        public AppointmentFixture followUp() {
            return type(AppointmentType.FOLLOW_UP);
        }

        /** Typed overload (P-06) — prefer it over the raw string so a type cannot be misspelt. */
        public AppointmentFixture type(AppointmentType appointmentType) {
            return type(Objects.requireNonNull(appointmentType, "appointment type").name());
        }

        public AppointmentFixture type(String appointmentType) {
            this.appointmentType = requireText(appointmentType, "appointment type");
            return this;
        }

        public AppointmentFixture provider(String providerId) {
            this.providerId = requireText(providerId, "appointment provider id");
            return this;
        }

        public AppointmentFixture slot(String slotId) {
            this.slotId = requireText(slotId, "appointment slot id");
            return this;
        }

        public AppointmentFixture durationMinutes(int durationMinutes) {
            if (durationMinutes <= 0) {
                throw new IllegalArgumentException(
                        "appointment duration must be positive but was " + durationMinutes);
            }
            this.durationMinutes = durationMinutes;
            return this;
        }

        public AppointmentFixture confirmed() {
            return status(AppointmentStatus.CONFIRMED);
        }

        public AppointmentFixture reschedulePending() {
            return status(AppointmentStatus.RESCHEDULE_PENDING);
        }

        public AppointmentFixture rescheduled() {
            return status(AppointmentStatus.RESCHEDULED);
        }

        public AppointmentFixture completed() {
            return status(AppointmentStatus.COMPLETED);
        }

        /** Typed overload (P-05) — prefer it over the raw string so a status cannot be misspelt. */
        public AppointmentFixture status(AppointmentStatus status) {
            return status(Objects.requireNonNull(status, "appointment status").name());
        }

        public AppointmentFixture status(String status) {
            this.status = requireText(status, "appointment status");
            return this;
        }

        public String save() {
            if (providerId == null) {
                throw new IllegalStateException(
                        "appointment " + id + " needs a provider - call provider(...) first");
            }
            if (slotId == null) {
                throw new IllegalStateException(
                        "appointment " + id + " needs a slot - call slot(...) first");
            }
            insertAppointment(id, patientName, appointmentType, status, providerId, slotId, durationMinutes);
            return id;
        }
    }
}
