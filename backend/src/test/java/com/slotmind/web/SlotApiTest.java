package com.slotmind.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-11 — AC-API-05 for the slot panel plus the brief's {@code PATCH /slots/{id}/status} (AC-FND-03).
 *
 * <p>The expected order is <strong>by start time, not by id</strong> ({@code SLT-001, SLT-003, SLT-002,
 * SLT-005, SLT-004, SLT-006} — Addendum A's minute offsets are 60/90/120/150/180/240), which is exactly
 * what a day view needs and what the assertion proves.
 *
 * <p>Cancelling a slot here changes the row and nothing else: the agentic loop that turns a cancellation
 * into a suggestion arrives with P-24, deliberately after the loop itself (P-22).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("AC-API-05 slot panel endpoints")
class SlotApiTest {

    private static final String SLOTS = "/slots";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    // ---------------------------------------------------------------- AC-API-05

    @Test
    @DisplayName("AC-API-05 GET /slots lists the day ordered by start time, as DTOs")
    void listSlotsReturnsTheDayInStartTimeOrder() throws Exception {
        mvc.perform(get(SLOTS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains(
                        "SLT-001", "SLT-003", "SLT-002", "SLT-005", "SLT-004", "SLT-006")))
                .andExpect(jsonPath("$[0].providerId").value("PRV-001"))
                .andExpect(jsonPath("$[0].status").value("BOOKED"))
                .andExpect(jsonPath("$[0].durationMinutes").value(30))
                .andExpect(jsonPath("$[0].startTime").exists())
                // AC-API-06: five flat fields, the provider as an id, never a nested entity.
                .andExpect(jsonPath("$[0].length()").value(5))
                .andExpect(jsonPath("$[0].provider").doesNotExist());
    }

    @Test
    @DisplayName("AC-API-05 GET /slots?status=OPEN returns the only two free slots")
    void listOpenSlots() throws Exception {
        mvc.perform(get(SLOTS).param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains("SLT-005", "SLT-004")));
    }

    @Test
    @DisplayName("AC-API-05 GET /slots?providerId= returns that clinician's day")
    void listSlotsOfOneProvider() throws Exception {
        mvc.perform(get(SLOTS).param("providerId", "PRV-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains("SLT-001", "SLT-003")));
    }

    @Test
    @DisplayName("AC-API-05 status and providerId filters compose")
    void listSlotsFiltersCompose() throws Exception {
        mvc.perform(get(SLOTS).param("status", "BOOKED").param("providerId", "PRV-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains("SLT-001", "SLT-003")));
    }

    // ---------------------------------------------------------------- AC-FND-03 + AC-DOM-05

    @Test
    @DisplayName("AC-API-05 PATCH /slots/{id}/status cancels a slot and renders its provider by id")
    void patchSlotStatusCancelsTheSlot() throws Exception {
        mvc.perform(patch(SLOTS + "/SLT-005/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("SLT-005"))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                // The provider id survives the closed transaction: the slot was loaded with it.
                .andExpect(jsonPath("$.providerId").value("PRV-004"));

        assertThat(text("select status from slots where id = 'SLT-005'")).isEqualTo("CANCELLED");
    }

    @Test
    @DisplayName("AC-FND-03 PATCH /slots/{id}/status with an unknown id returns 404 SLOT_NOT_FOUND")
    void patchStatusOfUnknownSlotIsNotFound() throws Exception {
        mvc.perform(patch(SLOTS + "/SLT-999/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SLOT_NOT_FOUND"))
                .andExpect(jsonPath("$.path").value(SLOTS + "/SLT-999/status"));
    }

    @Test
    @DisplayName("AC-API-02 PATCH /slots/{id}/status with a non-enum status returns 400 VALIDATION_FAILED")
    void patchSlotStatusWithUnknownTokenIsAValidationFailure() throws Exception {
        mvc.perform(patch(SLOTS + "/SLT-005/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"MAYBE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        assertThat(text("select status from slots where id = 'SLT-005'")).isEqualTo("OPEN");
    }

    @Test
    @DisplayName("AC-DOM-05 a cancelled slot can never be reopened: 409 ILLEGAL_STATE_TRANSITION")
    void reopeningACancelledSlotIsAConflict() throws Exception {
        mvc.perform(patch(SLOTS + "/SLT-005/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isOk());

        mvc.perform(patch(SLOTS + "/SLT-005/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OPEN\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ILLEGAL_STATE_TRANSITION"));

        assertThat(text("select status from slots where id = 'SLT-005'")).isEqualTo("CANCELLED");
    }

    private String text(String sql) {
        return jdbc.queryForObject(sql, String.class);
    }
}
