package com.slotmind.seed;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * P-02 — AC-FND-02: the production seed is Addendum A, loaded verbatim and never edited for a test.
 *
 * <p>This is a characterisation test: it locks the seed down so no later prompt can quietly change it.
 * Test-specific data must come from the {@code TestData} fixture builder (P-04), never from data.sql.
 *
 * <p>Rows are read through {@link JdbcTemplate} because the JPA entities only arrive in P-06; the
 * statements then move to repositories without changing a single assertion.
 */
@DataJpaTest
@ActiveProfiles("test")
@DisplayName("AC-FND-02 Addendum A loads unchanged")
class SeedContractTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("AC-FND-02 the seed contains exactly 5 providers, 6 slots and 4 appointments")
    void seedContainsExactlyFiveProvidersSixSlotsAndFourAppointments() {
        assertThat(count("providers")).isEqualTo(5);
        assertThat(count("slots")).isEqualTo(6);
        assertThat(count("appointments")).isEqualTo(4);
    }

    @Test
    @DisplayName("AC-FND-02 every seeded slot starts in the future relative to boot time")
    void everySeededSlotStartsInTheFuture() {
        LocalDateTime bootTime = LocalDateTime.now();

        Integer slotsInThePast = jdbc.queryForObject(
                "select count(*) from slots where start_time <= ?", Integer.class, Timestamp.valueOf(bootTime));
        Timestamp earliestStart = jdbc.queryForObject("select min(start_time) from slots", Timestamp.class);

        assertThat(slotsInThePast).isZero();
        assertThat(earliestStart).isNotNull();
        assertThat(earliestStart.toLocalDateTime()).isAfter(bootTime);
    }

    @Test
    @DisplayName("AC-FND-02 the seed keeps the demo shape: 2 OPEN slots, PRV-001 has 2 CONFIRMED, PRV-002 none, PRV-003 the only PEDIATRIC")
    void seedKeepsTheAddendumAShape() {
        List<String> openSlots = jdbc.queryForList(
                "select id from slots where status = 'OPEN' order by id", String.class);
        assertThat(openSlots).containsExactly("SLT-004", "SLT-005");

        assertThat(confirmedAppointmentsOf("PRV-001")).containsExactly("APT-001", "APT-002");
        assertThat(confirmedAppointmentsOf("PRV-002")).isEmpty();
        assertThat(confirmedAppointmentsOf("PRV-003")).containsExactly("APT-003");

        List<String> pediatricProviders = jdbc.queryForList(
                "select id from providers where specialty = 'PEDIATRIC' order by id", String.class);
        assertThat(pediatricProviders).containsExactly("PRV-003");
    }

    @Test
    @DisplayName("AC-FND-02 every provider, slot and appointment matches Addendum A")
    void seedRowsMatchAddendumA() {
        assertThat(rows("""
                select id || '|' || name || '|' || specialty || '|' || status
                  from providers order by id
                """))
                .containsExactly(
                        "PRV-001|Dr. Sarah Chen|GENERAL|BUSY",
                        "PRV-002|Dr. James Okonkwo|SPECIALIST|AVAILABLE",
                        "PRV-003|Dr. Priya Sharma|PEDIATRIC|BUSY",
                        "PRV-004|Dr. Rahul Verma|GENERAL|AVAILABLE",
                        "PRV-005|Dr. Ananya Iyer|SPECIALIST|BUSY");

        assertThat(rows("""
                select id || '|' || provider_id || '|' || duration_minutes || '|' || status
                  from slots order by id
                """))
                .containsExactly(
                        "SLT-001|PRV-001|30|BOOKED",
                        "SLT-002|PRV-001|30|BOOKED",
                        "SLT-003|PRV-003|45|BOOKED",
                        "SLT-004|PRV-002|30|OPEN",
                        "SLT-005|PRV-004|30|OPEN",
                        "SLT-006|PRV-005|60|BOOKED");

        assertThat(rows("""
                select id || '|' || patient_name || '|' || appointment_type || '|'
                       || provider_id || '|' || slot_id || '|' || status
                  from appointments order by id
                """))
                .containsExactly(
                        "APT-001|John Martinez|ROUTINE|PRV-001|SLT-001|CONFIRMED",
                        "APT-002|Emily Watson|FOLLOW_UP|PRV-001|SLT-002|CONFIRMED",
                        "APT-003|Aisha Patel|URGENT|PRV-003|SLT-003|CONFIRMED",
                        "APT-004|Robert Kim|ROUTINE|PRV-005|SLT-006|CONFIRMED");
    }

    private Integer count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    private List<String> rows(String query) {
        return jdbc.queryForList(query, String.class);
    }

    private List<String> confirmedAppointmentsOf(String providerId) {
        return jdbc.queryForList(
                "select id from appointments where provider_id = ? and status = 'CONFIRMED' order by id",
                String.class, providerId);
    }
}
