package com.slotmind.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Assertions shared by the Phase 4 loop tests.
 *
 * <p>Why a base class at all: these tests must not be {@code @Transactional} (an {@code AFTER_COMMIT}
 * listener never fires inside a rolled-back test transaction), so each of them has to put Addendum A back
 * before it runs. One {@link BeforeEach} here beats six copies that could drift, and the SQL helpers keep
 * every test's assertions about <em>state</em> rather than about JPA identity.
 *
 * <p>The class name deliberately does not end in {@code Test}, so Surefire never tries to run it.
 */
public abstract class AgentLoopTestSupport {

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void resetAddendumA() {
        SeedResetter.resetAddendumA(jdbc, dataSource);
    }

    protected void patchProviderStatus(String providerId, String status) throws Exception {
        mvc.perform(patch("/providers/" + providerId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"" + status + "\"}"))
                .andExpect(status().isOk());
    }

    protected void patchSlotStatus(String slotId, String status) throws Exception {
        mvc.perform(patch("/slots/" + slotId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"" + status + "\"}"))
                .andExpect(status().isOk());
    }

    /** Every suggestion as {@code appointmentId|triggerReason|status|recommendedSlotId}, oldest first. */
    protected List<String> suggestions() {
        return jdbc.query("""
                        select appointment_id, trigger_reason, status, recommended_slot_id
                          from reschedule_suggestions
                         order by id
                        """,
                (rs, rowNum) -> String.join("|",
                        rs.getString("appointment_id"),
                        rs.getString("trigger_reason"),
                        rs.getString("status"),
                        String.valueOf(rs.getString("recommended_slot_id"))));
    }

    protected int suggestionCount() {
        return count("reschedule_suggestions");
    }

    protected int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    protected String providerStatus(String providerId) {
        return jdbc.queryForObject("select status from providers where id = ?", String.class, providerId);
    }

    protected String appointmentStatus(String appointmentId) {
        return jdbc.queryForObject("select status from appointments where id = ?", String.class, appointmentId);
    }

    protected String appointmentSlot(String appointmentId) {
        return jdbc.queryForObject("select slot_id from appointments where id = ?", String.class, appointmentId);
    }

    protected String slotStatus(String slotId) {
        return jdbc.queryForObject("select status from slots where id = ?", String.class, slotId);
    }
}
