package com.slotmind.support;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.util.Objects;

/**
 * Restores Addendum A between tests that are <em>not</em> {@code @Transactional}.
 *
 * <p>Phase 4 is the first part of the build that must really commit: an {@code AFTER_COMMIT} listener
 * cannot be proven inside a rolled-back test transaction (AC-AGT-11 is precisely the case where the commit
 * never happens). Those tests therefore own the shared H2 database, and each one starts from the same
 * world the demo starts from by deleting its own rows and replaying {@code data.sql}.
 *
 * <p>The script is executed, never edited (AC-FND-02): reset means "Addendum A again", not "a slightly
 * different clinic". Deletes run child-first so the foreign keys Hibernate generated stay satisfied.
 */
public final class SeedResetter {

    private SeedResetter() {
    }

    public static void resetAddendumA(JdbcTemplate jdbc, DataSource dataSource) {
        Objects.requireNonNull(jdbc, "jdbc");
        Objects.requireNonNull(dataSource, "dataSource");

        jdbc.execute("delete from reschedule_suggestions");
        jdbc.execute("delete from appointments");
        jdbc.execute("delete from slots");
        jdbc.execute("delete from providers");

        ResourceDatabasePopulator populator =
                new ResourceDatabasePopulator(new ClassPathResource("data.sql"));
        populator.setSqlScriptEncoding("UTF-8");
        DatabasePopulatorUtils.execute(populator, dataSource);
    }
}
