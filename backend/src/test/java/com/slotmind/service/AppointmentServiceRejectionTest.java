package com.slotmind.service;

import com.slotmind.domain.exception.BookingRejectedException;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.support.TestData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * P-08 — AC-DOM-06…09: the four ways a booking can be refused, one table, one assertion set.
 *
 * <p>Each case is a small world built by {@link TestData} instead of an Addendum A row: the seed's slots
 * are the demo's fixtures and other suites share this in-memory database, so a test that depended on
 * {@code SLT-001} still being {@code BOOKED} would be a trap for whoever frees it later (AC-CONC-01).
 * The class is {@link Transactional} for the same reason the fixture builder asks for it — every row,
 * including the ones a buggy implementation might write, is rolled back at the end of each invocation.
 *
 * <p>"No row is created" is asserted three ways: the appointment count is unchanged, no appointment
 * carries the rejected patient's name, and the slot keeps both its status and its {@code @Version}
 * (a version bump would mean Hibernate actually issued an {@code UPDATE}).
 *
 * <p>Cases run in their own transaction, so the same ids can be reused for every row of the table.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("AC-DOM-06…09 booking rejections")
class AppointmentServiceRejectionTest {

    private static final String PATIENT = "Rejected Patient";
    private static final String OWNER_PROVIDER = "PRV-920";
    private static final String OTHER_PROVIDER = "PRV-928";
    private static final String SLOT = "SLT-921";

    @Autowired
    private AppointmentService appointmentService;
    @Autowired
    private JdbcTemplate jdbc;

    static Stream<Arguments> rejections() {
        return Stream.of(
                arguments("AC-DOM-06 booking a BOOKED slot",
                        ProviderStatus.AVAILABLE, SlotStatus.BOOKED, false,
                        BookingRejectedException.SLOT_NOT_AVAILABLE),
                arguments("AC-DOM-07 booking a CANCELLED slot",
                        ProviderStatus.AVAILABLE, SlotStatus.CANCELLED, false,
                        BookingRejectedException.SLOT_NOT_AVAILABLE),
                arguments("AC-DOM-08 booking an OFFLINE provider",
                        ProviderStatus.OFFLINE, SlotStatus.OPEN, false,
                        BookingRejectedException.PROVIDER_OFFLINE),
                arguments("AC-DOM-09 booking a slot of another provider",
                        ProviderStatus.AVAILABLE, SlotStatus.OPEN, true,
                        BookingRejectedException.SLOT_PROVIDER_MISMATCH));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rejections")
    @DisplayName("AC-DOM-06…09 a rejected booking reports its code and writes no row")
    void rejectedBookingReportsItsCodeAndWritesNothing(String scenario, ProviderStatus ownerStatus,
                                                       SlotStatus slotStatus, boolean requestAnotherProvider,
                                                       String expectedCode) {
        TestData fixtures = TestData.using(jdbc);
        fixtures.provider(OWNER_PROVIDER).name("Dr. Rejection Owner").general().status(ownerStatus).save();
        fixtures.slot(SLOT).provider(OWNER_PROVIDER)
                .startTime(LocalDateTime.now().plusHours(2)).status(slotStatus).save();
        String requestedProviderId = requestAnotherProvider
                ? fixtures.provider(OTHER_PROVIDER).name("Dr. Requested").general().available().save()
                : OWNER_PROVIDER;

        Integer appointmentsBefore = count("appointments");
        Long slotVersionBefore = jdbc.queryForObject("select version from slots where id = ?", Long.class, SLOT);

        assertThatThrownBy(() -> appointmentService.book(
                PATIENT, AppointmentType.ROUTINE, requestedProviderId, SLOT))
                .as(scenario)
                .isInstanceOfSatisfying(BookingRejectedException.class,
                        rejection -> assertThat(rejection.code()).isEqualTo(expectedCode));

        assertThat(count("appointments")).isEqualTo(appointmentsBefore);
        assertThat(jdbc.queryForObject(
                "select count(*) from appointments where patient_name = ?", Integer.class, PATIENT)).isZero();
        assertThat(text("select status from slots where id = ?", SLOT)).isEqualTo(slotStatus.name());
        assertThat(jdbc.queryForObject("select version from slots where id = ?", Long.class, SLOT))
                .isEqualTo(slotVersionBefore);
        assertThat(text("select status from providers where id = ?", OWNER_PROVIDER)).isEqualTo(ownerStatus.name());
    }

    private Integer count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    private String text(String sql, String arg) {
        return jdbc.queryForObject(sql, String.class, arg);
    }
}
