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
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-11 — AC-API-01/02 and AC-API-05 for the provider panel: {@code GET /providers} and
 * {@code PATCH /providers/{id}/status}.
 *
 * <p>Full-stack on purpose. A {@code @WebMvcTest} with a stubbed service would happily return
 * {@code PROVIDER_NOT_FOUND} for every id, including the ones that exist; running the real repository and
 * the real state machine is what makes {@code 404}, {@code 400} and the persisted status mean something.
 *
 * <p>Each test is {@link Transactional}, so the status flips are rolled back and the shared in-memory
 * database keeps Addendum A intact for every other suite.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("AC-API-01/02/05 provider panel endpoints")
class ProviderApiTest {

    private static final String PROVIDERS = "/providers";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    // ---------------------------------------------------------------- AC-API-05

    @Test
    @DisplayName("AC-API-05 GET /providers lists the clinic, ordered by id, as DTOs")
    void listProvidersReturnsTheClinic() throws Exception {
        mvc.perform(get(PROVIDERS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains(
                        "PRV-001", "PRV-002", "PRV-003", "PRV-004", "PRV-005")))
                .andExpect(jsonPath("$[0].name").value("Dr. Sarah Chen"))
                .andExpect(jsonPath("$[0].specialty").value("GENERAL"))
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"))
                // AC-API-06: a flat DTO, four fields, no entity leakage.
                .andExpect(jsonPath("$[0].length()").value(4));
    }

    @Test
    @DisplayName("AC-API-05 GET /providers?status=BUSY feeds the panel's offline candidates")
    void listProvidersFiltersByStatus() throws Exception {
        mvc.perform(get(PROVIDERS).param("status", "BUSY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains("PRV-002", "PRV-003", "PRV-005")));
    }

    // ---------------------------------------------------------------- AC-API-01 / AC-API-02

    @Test
    @DisplayName("AC-API-01 PATCH /providers/{id}/status sets the status and returns the updated provider")
    void patchStatusUpdatesTheProvider() throws Exception {
        mvc.perform(patch(PROVIDERS + "/PRV-001/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OFFLINE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("PRV-001"))
                .andExpect(jsonPath("$.status").value("OFFLINE"));

        assertThat(text("select status from providers where id = 'PRV-001'")).isEqualTo("OFFLINE");
    }

    @Test
    @DisplayName("AC-API-01 PATCH /providers/{id}/status with an unknown id returns 404 PROVIDER_NOT_FOUND")
    void patchStatusOfUnknownProviderIsNotFound() throws Exception {
        mvc.perform(patch(PROVIDERS + "/PRV-999/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OFFLINE\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("PROVIDER_NOT_FOUND"))
                .andExpect(jsonPath("$.path").value(PROVIDERS + "/PRV-999/status"))
                .andExpect(jsonPath("$.length()").value(5));
    }

    @Test
    @DisplayName("AC-API-02 PATCH /providers/{id}/status with a non-enum status returns 400 VALIDATION_FAILED")
    void patchStatusWithUnknownTokenIsAValidationFailure() throws Exception {
        mvc.perform(patch(PROVIDERS + "/PRV-001/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"TELEPATHY\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        assertThat(text("select status from providers where id = 'PRV-001'")).isEqualTo("AVAILABLE");
    }

    @Test
    @DisplayName("AC-API-02 PATCH /providers/{id}/status without a status returns 400 VALIDATION_FAILED")
    void patchStatusWithoutAStatusIsAValidationFailure() throws Exception {
        mvc.perform(patch(PROVIDERS + "/PRV-001/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(containsString("status")));

        assertThat(text("select status from providers where id = 'PRV-001'")).isEqualTo("AVAILABLE");
    }

    // ---------------------------------------------------------------- AC-DOM-05 over HTTP

    @Test
    @DisplayName("AC-DOM-05 an illegal provider transition returns 409 ILLEGAL_STATE_TRANSITION and changes nothing")
    void illegalProviderTransitionIsAConflict() throws Exception {
        // OFFLINE -> BUSY is not in the machine (OFFLINE may only go back to AVAILABLE).
        mvc.perform(patch(PROVIDERS + "/PRV-001/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OFFLINE\"}"))
                .andExpect(status().isOk());

        mvc.perform(patch(PROVIDERS + "/PRV-001/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"BUSY\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("ILLEGAL_STATE_TRANSITION"));

        assertThat(text("select status from providers where id = 'PRV-001'")).isEqualTo("OFFLINE");
    }

    private String text(String sql) {
        return jdbc.queryForObject(sql, String.class);
    }
}
