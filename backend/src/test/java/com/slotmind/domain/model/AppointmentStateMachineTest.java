package com.slotmind.domain.model;

import com.slotmind.domain.exception.IllegalStateTransition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.slotmind.domain.model.AppointmentStatus.CONFIRMED;
import static com.slotmind.domain.model.AppointmentStatus.COMPLETED;
import static com.slotmind.domain.model.AppointmentStatus.RESCHEDULED;
import static com.slotmind.domain.model.AppointmentStatus.RESCHEDULE_PENDING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * P-05 — AC-DOM-01 / AC-DOM-05: the appointment lifecycle is explicit, exhaustive and pure.
 *
 * <p>No Spring, no database, no clock: a transition table and an enum. The point is that an illegal
 * move is unrepresentable rather than merely "unlikely to happen in the demo".
 */
@DisplayName("AC-DOM-01 appointment state machine")
class AppointmentStateMachineTest {

    @Test
    @DisplayName("AC-DOM-01 the legal path CONFIRMED -> RESCHEDULE_PENDING -> RESCHEDULED -> COMPLETED passes, and CONFIRMED -> COMPLETED is allowed")
    void legalTransitionsPass() {
        AppointmentStatus status = CONFIRMED;

        status = status.transitionTo(RESCHEDULE_PENDING);
        status = status.transitionTo(RESCHEDULED);
        status = status.transitionTo(COMPLETED);

        assertThat(status).isEqualTo(COMPLETED);
        assertThat(CONFIRMED.transitionTo(COMPLETED)).isEqualTo(COMPLETED);
    }

    @Test
    @DisplayName("AC-DOM-01 the appointment machine allows exactly the four declared transitions and nothing else")
    void machineAllowsExactlyTheDeclaredTransitions() {
        assertThat(allowedPairs()).containsExactlyInAnyOrder(
                "CONFIRMED->RESCHEDULE_PENDING",
                "CONFIRMED->COMPLETED",
                "RESCHEDULE_PENDING->RESCHEDULED",
                "RESCHEDULED->COMPLETED");
    }

    @Test
    @DisplayName("AC-DOM-05 COMPLETED -> RESCHEDULE_PENDING throws IllegalStateTransition and leaves the machine intact")
    void completedCannotGoBackToPending() {
        assertThatThrownBy(() -> COMPLETED.transitionTo(RESCHEDULE_PENDING))
                .isInstanceOf(IllegalStateTransition.class)
                .hasMessageContaining("Appointment")
                .hasMessageContaining("COMPLETED")
                .hasMessageContaining("RESCHEDULE_PENDING");

        assertThat(COMPLETED.allowedTransitions()).isEmpty();
        assertThat(COMPLETED.canReach(RESCHEDULE_PENDING)).isFalse();
        assertThat(RESCHEDULE_PENDING.transitionTo(RESCHEDULED)).isEqualTo(RESCHEDULED);
    }

    private Set<String> allowedPairs() {
        return Stream.of(AppointmentStatus.values())
                .flatMap(from -> Arrays.stream(AppointmentStatus.values())
                        .filter(from::canReach)
                        .map(to -> from + "->" + to))
                .collect(Collectors.toSet());
    }
}
