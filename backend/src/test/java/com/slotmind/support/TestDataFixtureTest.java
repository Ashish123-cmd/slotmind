package com.slotmind.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * P-04 — AC-FND-02: test-specific data comes from the {@code TestData} builder, never from
 * {@code data.sql}. Addendum A stays byte-identical for the demo, and every later prompt gets its
 * extra providers, slots and appointments from here.
 *
 * <p>The test is a trivial {@code @DataJpaTest} on purpose: it proves the builder writes rows the
 * persistence layer can read back, and that it only ever adds to the seed.
 */
@DataJpaTest
@ActiveProfiles("test")
@DisplayName("AC-FND-02 test fixtures extend Addendum A without editing it")
class TestDataFixtureTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("AC-FND-02 a fixture provider with two open slots is persisted and reads back field-for-field")
    void fixtureProviderWithTwoOpenSlotsReadsBackFieldForField() {
        TestData fixtures = TestData.using(jdbc);
        LocalDateTime firstStart = LocalDateTime.now().plusHours(2).truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime secondStart = firstStart.plusMinutes(30);

        String providerId = fixtures.provider("PRV-900")
                .name("Dr. Fixture Fowler")
                .general()
                .available()
                .save();
        String firstSlotId = fixtures.slot("SLT-901").provider(providerId).startTime(firstStart).open().save();
        String secondSlotId = fixtures.slot("SLT-902").provider(providerId).startTime(secondStart).open().save();

        assertThat(providerId).isEqualTo("PRV-900");
        assertThat(text("select name from providers where id = ?", providerId)).isEqualTo("Dr. Fixture Fowler");
        assertThat(text("select specialty from providers where id = ?", providerId)).isEqualTo("GENERAL");
        assertThat(text("select status from providers where id = ?", providerId)).isEqualTo("AVAILABLE");

        assertThat(firstSlotId).isEqualTo("SLT-901");
        assertThat(secondSlotId).isEqualTo("SLT-902");
        assertThat(ids("select id from slots where provider_id = ? order by id", providerId))
                .containsExactly("SLT-901", "SLT-902");
        assertThat(ids("select status from slots where provider_id = ? order by id", providerId))
                .containsExactly("OPEN", "OPEN");
        assertThat(times("select start_time from slots where provider_id = ? order by id", providerId))
                .containsExactly(firstStart, secondStart);
        assertThat(jdbc.queryForObject(
                "select duration_minutes from slots where id = ?", Integer.class, firstSlotId)).isEqualTo(30);
    }

    @Test
    @DisplayName("AC-FND-02 fixtures are additive: a provider, two open slots and an appointment leave every Addendum A row untouched")
    void fixturesAreAdditiveAndLeaveTheSeedUntouched() {
        TestData fixtures = TestData.using(jdbc);
        LocalDateTime start = LocalDateTime.now().plusHours(3).truncatedTo(ChronoUnit.SECONDS);

        fixtures.provider("PRV-901").save();
        fixtures.slot("SLT-911").provider("PRV-901").startTime(start).save();
        fixtures.slot("SLT-912").provider("PRV-901").startTime(start.plusMinutes(30)).save();
        String appointmentId = fixtures.appointment("APT-900")
                .patient("Fixture Patient")
                .routine()
                .provider("PRV-901")
                .slot("SLT-911")
                .save();

        assertThat(appointmentId).isEqualTo("APT-900");
        assertThat(text("select status from appointments where id = ?", appointmentId)).isEqualTo("CONFIRMED");
        assertThat(text("select specialty from providers where id = ?", "PRV-901")).isEqualTo("GENERAL");
        assertThat(count("providers")).isEqualTo(6);
        assertThat(count("slots")).isEqualTo(8);
        assertThat(count("appointments")).isEqualTo(5);

        assertThat(ids("select id from appointments where id like 'APT-00%' order by id", null))
                .containsExactly("APT-001", "APT-002", "APT-003", "APT-004");
        assertThat(ids("select id from slots where id in ('SLT-004', 'SLT-005') and status = 'OPEN' order by id", null))
                .containsExactly("SLT-004", "SLT-005");
        assertThat(text("select name from providers where id = ?", "PRV-001")).isEqualTo("Dr. Sarah Chen");
        assertThat(ids("select id from providers where specialty = 'PEDIATRIC' order by id", null))
                .containsExactly("PRV-003");
    }

    @Test
    @DisplayName("AC-FND-02 a slot fixture without a provider is rejected before it reaches the database")
    void slotFixtureNeedsAProvider() {
        TestData fixtures = TestData.using(jdbc);

        assertThatThrownBy(() -> fixtures.slot("SLT-999")
                .startTime(LocalDateTime.now().plusHours(1))
                .open()
                .save())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("provider");

        assertThat(count("slots")).isEqualTo(6);
    }

    private Integer count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    private String text(String sql, String arg) {
        return jdbc.queryForObject(sql, String.class, arg);
    }

    private List<String> ids(String sql, String arg) {
        return arg == null ? jdbc.queryForList(sql, String.class) : jdbc.queryForList(sql, String.class, arg);
    }

    private List<LocalDateTime> times(String sql, String arg) {
        return jdbc.queryForList(sql, Timestamp.class, arg).stream()
                .map(Timestamp::toLocalDateTime)
                .toList();
    }
}
