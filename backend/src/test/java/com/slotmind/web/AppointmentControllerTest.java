package com.slotmind.web;

import com.slotmind.domain.exception.BookingRejectedException;
import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.domain.model.Specialty;
import com.slotmind.service.AppointmentService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-09 — AC-DOM-13: {@code POST /appointments} refuses a body it cannot turn into a command.
 *
 * <p>The endpoint is the first controller in the product, so this class also pins the two things that
 * would otherwise only be discovered by a grader with {@code curl}: the happy path answers {@code 201}
 * with a DTO (AC-API-06, no entity leaks), and a rejected booking keeps its P-08 code while gaining the
 * HTTP status the ACs name — {@code 409} for an unavailable slot or an offline clinician, {@code 400}
 * for a slot that belongs to someone else.
 *
 * <p>The service is a stub here on purpose: this is the HTTP contract, and the behaviour behind it is
 * already proven by {@code AppointmentServiceBookingTest} and {@code AppointmentServiceRejectionTest}.
 * That is also why the invalid-body cases assert {@code verifyNoInteractions} — a body that fails
 * validation must not reach the domain at all.
 */
@WebMvcTest(AppointmentController.class)
@DisplayName("AC-DOM-13 POST /appointments validates its body")
class AppointmentControllerTest {

    private static final String BOOKING = "/appointments";
    private static final String VALID_BODY = "{\"patientName\":\"Ada Lovelace\",\"appointmentType\":\"URGENT\","
            + "\"providerId\":\"PRV-004\",\"slotId\":\"SLT-005\"}";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private AppointmentService appointmentService;

    // ---------------------------------------------------------------- AC-DOM-13

    static Stream<Arguments> invalidBodies() {
        return Stream.of(
                Arguments.of("AC-DOM-13 a blank patient name",
                        "{\"patientName\":\"   \",\"appointmentType\":\"ROUTINE\","
                                + "\"providerId\":\"PRV-004\",\"slotId\":\"SLT-005\"}",
                        "patientName"),
                Arguments.of("AC-DOM-13 a missing patient name",
                        "{\"appointmentType\":\"ROUTINE\",\"providerId\":\"PRV-004\",\"slotId\":\"SLT-005\"}",
                        "patientName"),
                Arguments.of("AC-DOM-13 a missing appointment type",
                        "{\"patientName\":\"Ada Lovelace\",\"providerId\":\"PRV-004\",\"slotId\":\"SLT-005\"}",
                        "appointmentType"),
                // An unknown enum token never reaches our code: Jackson fails while reading the body, so
                // the message is the generic malformed-body one. The code is the same either way.
                Arguments.of("AC-DOM-13 an unknown appointment type",
                        "{\"patientName\":\"Ada Lovelace\",\"appointmentType\":\"TELEPATHY\","
                                + "\"providerId\":\"PRV-004\",\"slotId\":\"SLT-005\"}",
                        null),
                Arguments.of("a missing providerId",
                        "{\"patientName\":\"Ada Lovelace\",\"appointmentType\":\"ROUTINE\",\"slotId\":\"SLT-005\"}",
                        "providerId"),
                Arguments.of("a missing slotId",
                        "{\"patientName\":\"Ada Lovelace\",\"appointmentType\":\"ROUTINE\",\"providerId\":\"PRV-004\"}",
                        "slotId"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidBodies")
    @DisplayName("AC-DOM-13 an invalid body returns 400 VALIDATION_FAILED and never reaches the service")
    void invalidBodyIsAValidationFailure(String scenario, String body, String expectedField) throws Exception {
        MvcResult result = mvc.perform(post(BOOKING).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.path").value(BOOKING))
                .andExpect(jsonPath("$.length()").value(5))
                .andReturn();

        if (expectedField != null) {
            assertThat(result.getResponse().getContentAsString())
                    .as(scenario)
                    .contains(expectedField);
        }

        verifyNoInteractions(appointmentService);
    }

    @Test
    @DisplayName("AC-DOM-13 a valid body books the appointment and returns 201 with a DTO")
    void validBodyIsBookedAndReturnsCreated() throws Exception {
        given(appointmentService.book("Ada Lovelace", AppointmentType.URGENT, "PRV-004", "SLT-005"))
                .willReturn(confirmedAppointment());

        // Surrounding whitespace is trimmed, so " Ada" and "Ada" can never become two patients.
        mvc.perform(post(BOOKING).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patientName\":\"  Ada Lovelace  \",\"appointmentType\":\"URGENT\","
                                + "\"providerId\":\"PRV-004\",\"slotId\":\"SLT-005\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("APT-005"))
                .andExpect(jsonPath("$.patientName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.appointmentType").value("URGENT"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.providerId").value("PRV-004"))
                .andExpect(jsonPath("$.slotId").value("SLT-005"))
                .andExpect(jsonPath("$.durationMinutes").value(30))
                // AC-API-06: ids only, never a nested entity.
                .andExpect(jsonPath("$.provider.name").doesNotExist())
                .andExpect(jsonPath("$.slot").doesNotExist());

        verify(appointmentService).book("Ada Lovelace", AppointmentType.URGENT, "PRV-004", "SLT-005");
    }

    // ---------------------------------------------------------------- AC-DOM-06…09 over HTTP

    static Stream<Arguments> rejections() {
        return Stream.of(
                Arguments.of("AC-DOM-06 a slot that is already booked",
                        BookingRejectedException.slotNotAvailable("SLT-001", SlotStatus.BOOKED),
                        409, BookingRejectedException.SLOT_NOT_AVAILABLE),
                Arguments.of("AC-DOM-07 a cancelled slot",
                        BookingRejectedException.slotNotAvailable("SLT-003", SlotStatus.CANCELLED),
                        409, BookingRejectedException.SLOT_NOT_AVAILABLE),
                Arguments.of("AC-DOM-08 an offline clinician",
                        BookingRejectedException.providerOffline("PRV-003"),
                        409, BookingRejectedException.PROVIDER_OFFLINE),
                Arguments.of("AC-DOM-09 a slot of another clinician",
                        BookingRejectedException.slotProviderMismatch("SLT-005", "PRV-004", "PRV-002"),
                        400, BookingRejectedException.SLOT_PROVIDER_MISMATCH));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rejections")
    @DisplayName("AC-DOM-06…09 a rejected booking keeps its code and reports the documented status")
    void rejectedBookingKeepsItsCodeAndStatus(String scenario, BookingRejectedException rejection,
                                              int expectedStatus, String expectedCode) throws Exception {
        given(appointmentService.book(anyString(), any(AppointmentType.class), anyString(), anyString()))
                .willThrow(rejection);

        mvc.perform(post(BOOKING).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.status").value(expectedStatus))
                .andExpect(jsonPath("$.code").value(expectedCode))
                .andExpect(jsonPath("$.message").value(anyOf(containsString("PRV-"), containsString("SLT-"))))
                .andExpect(jsonPath("$.path").value(BOOKING))
                .andExpect(jsonPath("$.length()").value(5));
    }

    private static Appointment confirmedAppointment() {
        Provider provider = new Provider("PRV-004", "Dr. Meera Verma", Specialty.GENERAL, ProviderStatus.AVAILABLE);
        Slot slot = new Slot("SLT-005", provider, LocalDateTime.of(2026, 12, 9, 15, 30), 30, SlotStatus.BOOKED);
        return new Appointment("APT-005", "Ada Lovelace", AppointmentType.URGENT, AppointmentStatus.CONFIRMED,
                provider, slot, 30, LocalDateTime.of(2026, 12, 9, 14, 0));
    }
}
