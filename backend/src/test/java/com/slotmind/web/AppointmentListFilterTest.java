package com.slotmind.web;

import com.slotmind.support.TestData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-10 — AC-DOM-12: {@code GET /appointments?status=…} filters by status, and {@code providerId} and
 * {@code type} compose with it.
 *
 * <p><strong>Why the whole stack instead of {@code @WebMvcTest}.</strong> The criterion is about what the
 * query returns, not about how a parameter is bound. A slice with a stubbed service would assert that the
 * controller forwards a string, and would stay green while the filter did nothing — exactly the bug this
 * criterion exists to catch. So this test runs the real controller, the real service and the real
 * repository against H2.
 *
 * <p><strong>The fixture world.</strong> Two fixture-only clinicians ({@code PRV-930}, {@code PRV-931})
 * own four appointments, three of them {@code RESCHEDULE_PENDING} with different types. Because no
 * Addendum A row mentions those clinicians, the expected result sets are exact — the test can assert
 * "exactly these ids, in this order" rather than "contains at least", and it keeps working when other
 * suites mutate the seed's appointments (P-18 will). The class is {@link Transactional}, so the fixtures
 * are rolled back and the shared in-memory database is left as it was.
 *
 * <p>Ordering is {@code createdAt ASC, id ASC} — the desk works oldest-first (mirroring AC-API-04 for
 * suggestions). For these fixtures creation order and id order agree, so the expected lists are stable.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("AC-DOM-12 filterable appointment list")
class AppointmentListFilterTest {

    private static final String LIST = "/appointments";
    private static final String OWN_PROVIDER = "PRV-930";
    private static final String OTHER_PROVIDER = "PRV-931";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("AC-DOM-12 ?status=RESCHEDULE_PENDING returns only pending appointments")
    void statusFilterReturnsOnlyMatchingAppointments() throws Exception {
        buildFixtureWorld();

        mvc.perform(get(LIST).param("status", "RESCHEDULE_PENDING"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$[*].id").value(contains("APT-930", "APT-931", "APT-932")))
                .andExpect(jsonPath("$[0].patientName").value("Pending Routine"))
                .andExpect(jsonPath("$[0].appointmentType").value("ROUTINE"))
                .andExpect(jsonPath("$[0].providerId").value(OWN_PROVIDER))
                .andExpect(jsonPath("$[0].slotId").value("SLT-930"))
                // AC-API-06: ids only, never the entity graph.
                .andExpect(jsonPath("$[0].provider").doesNotExist())
                .andExpect(jsonPath("$[0].slot").doesNotExist());
    }

    @Test
    @DisplayName("AC-DOM-12 status and providerId compose")
    void statusAndProviderFilterCompose() throws Exception {
        buildFixtureWorld();

        mvc.perform(get(LIST).param("status", "RESCHEDULE_PENDING").param("providerId", OWN_PROVIDER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains("APT-930", "APT-931")));
    }

    @Test
    @DisplayName("AC-DOM-12 status and type compose")
    void statusAndTypeFilterCompose() throws Exception {
        buildFixtureWorld();

        mvc.perform(get(LIST).param("status", "RESCHEDULE_PENDING").param("type", "URGENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains("APT-931")));
    }

    @Test
    @DisplayName("AC-DOM-12 providerId filters on its own, so status stays optional")
    void providerFilterWorksWithoutStatus() throws Exception {
        buildFixtureWorld();

        mvc.perform(get(LIST).param("providerId", OWN_PROVIDER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains("APT-930", "APT-931", "APT-933")));
    }

    @Test
    @DisplayName("AC-DOM-12 type and providerId compose without status")
    void typeAndProviderFilterComposeWithoutStatus() throws Exception {
        buildFixtureWorld();

        mvc.perform(get(LIST).param("type", "ROUTINE").param("providerId", OTHER_PROVIDER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains("APT-932")));
    }

    @Test
    @DisplayName("AC-DOM-12 no filter returns every appointment, including Addendum A")
    void unfilteredListReturnsEverything() throws Exception {
        buildFixtureWorld();

        mvc.perform(get(LIST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(hasItems(
                        "APT-001", "APT-002", "APT-003", "APT-004",
                        "APT-930", "APT-931", "APT-932", "APT-933")));
    }

    @Test
    @DisplayName("AC-DOM-12 an unknown status token is a 400 VALIDATION_FAILED, not a 500")
    void unknownStatusTokenIsAValidationFailure() throws Exception {
        mvc.perform(get(LIST).param("status", "NOPE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.path").value(LIST));
    }

    /**
     * The same endpoint with the test transaction switched <em>off</em>: the query runs in its own
     * transaction that closes before the DTO mapping, which is exactly what production does with
     * {@code open-in-view: false}. A lazy proxy reaching the mapper would blow up here and nowhere else.
     *
     * <p>It reads whatever rows the database holds — no fixtures — so it can neither pollute the shared
     * database nor break when another suite changes the seed's statuses.
     */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("AC-DOM-12 the list maps to DTOs after its transaction has closed")
    void listMapsToDtosAfterTheTransactionCloses() throws Exception {
        mvc.perform(get(LIST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isNotEmpty())
                .andExpect(jsonPath("$[*].id").value(everyItem(notNullValue())))
                .andExpect(jsonPath("$[*].providerId").value(everyItem(notNullValue())))
                .andExpect(jsonPath("$[*].slotId").value(everyItem(notNullValue())));
    }

    /**
     * Four appointments on two fixture-only clinicians: three {@code RESCHEDULE_PENDING} (ROUTINE, URGENT,
     * and a ROUTINE on the other clinician) and one {@code CONFIRMED}, so every filter has something to
     * exclude.
     */
    private void buildFixtureWorld() {
        TestData fixtures = TestData.using(jdbc);
        LocalDateTime firstStart = LocalDateTime.now().plusHours(3);

        fixtures.provider(OWN_PROVIDER).name("Dr. Gridley Own").general().available().save();
        fixtures.provider(OTHER_PROVIDER).name("Dr. Gridley Other").general().available().save();

        fixtures.slot("SLT-930").provider(OWN_PROVIDER).startTime(firstStart).booked().save();
        fixtures.slot("SLT-931").provider(OWN_PROVIDER).startTime(firstStart.plusMinutes(30)).booked().save();
        fixtures.slot("SLT-932").provider(OTHER_PROVIDER).startTime(firstStart.plusMinutes(60)).booked().save();
        fixtures.slot("SLT-933").provider(OWN_PROVIDER).startTime(firstStart.plusMinutes(90)).booked().save();

        fixtures.appointment("APT-930").patient("Pending Routine").routine()
                .provider(OWN_PROVIDER).slot("SLT-930").reschedulePending().save();
        fixtures.appointment("APT-931").patient("Pending Urgent").urgent()
                .provider(OWN_PROVIDER).slot("SLT-931").reschedulePending().save();
        fixtures.appointment("APT-932").patient("Other Pending").routine()
                .provider(OTHER_PROVIDER).slot("SLT-932").reschedulePending().save();
        fixtures.appointment("APT-933").patient("Still Confirmed").routine()
                .provider(OWN_PROVIDER).slot("SLT-933").confirmed().save();
    }
}
