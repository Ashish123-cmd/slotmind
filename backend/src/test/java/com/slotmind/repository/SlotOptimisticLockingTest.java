package com.slotmind.repository;

import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * P-06 — AC-DOM-11: {@code Slot} carries a {@code @Version}, so the database — not the service layer —
 * decides who wins when two writers touch the same slot.
 *
 * <p>This is the mechanism the whole demo rests on: accept-time locking (AC-CONC-01/02) turns a
 * double-booking into a 409 instead of two live appointments on one slot. The proof is done here, at
 * the persistence layer, before any service or endpoint exists.
 *
 * <p><strong>Why the competing write is applied out of band.</strong> A {@code @DataJpaTest} runs inside
 * one transaction with one persistence context, so the second repository call would see the very same
 * managed instance — there is no way to hold two open sessions on one row without committing. The test
 * therefore moves the row on with plain SQL (exactly like a competing, committed writer would) and then
 * lets this session flush its stale copy: Hibernate's {@code UPDATE ... WHERE version = ?} matches zero
 * rows and Spring raises {@link OptimisticLockingFailureException}. AC-CONC-09 (P-20) repeats this
 * assertion with two real threads and two committed transactions.
 */
@DataJpaTest
@ActiveProfiles("test")
@DisplayName("AC-DOM-11 optimistic locking on Slot")
class SlotOptimisticLockingTest {

    @Autowired
    private SlotRepository slotRepository;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("AC-DOM-11 every slot update increments @Version, starting from the seeded 0")
    void versionIncrementsOnEveryUpdate() {
        Slot slot = slotRepository.findById("SLT-005").orElseThrow();
        assertThat(slot.getVersion()).isZero();

        slot.changeStatus(SlotStatus.BOOKED);
        Slot saved = slotRepository.saveAndFlush(slot);

        assertThat(saved.getVersion()).isEqualTo(1L);
        assertThat(saved.getStatus()).isEqualTo(SlotStatus.BOOKED);
        assertThat(jdbc.queryForObject("select version from slots where id = 'SLT-005'", Long.class))
                .isEqualTo(1L);
    }

    @Test
    @DisplayName("AC-DOM-11 saving a stale Slot throws OptimisticLockingFailureException and the winner's write stands")
    void staleSlotWriteIsRejected() {
        Slot stale = slotRepository.findById("SLT-005").orElseThrow();
        assertThat(stale.getVersion()).isZero();
        stale.changeStatus(SlotStatus.BOOKED);

        // A competing writer commits first: the row is now at version 1 and CANCELLED.
        jdbc.update("update slots set status = ?, version = version + 1 where id = ?",
                SlotStatus.CANCELLED.name(), "SLT-005");

        assertThatThrownBy(() -> slotRepository.saveAndFlush(stale))
                .isInstanceOf(OptimisticLockingFailureException.class);

        assertThat(jdbc.queryForObject("select status from slots where id = 'SLT-005'", String.class))
                .isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject("select version from slots where id = 'SLT-005'", Long.class))
                .isEqualTo(1L);
    }
}
