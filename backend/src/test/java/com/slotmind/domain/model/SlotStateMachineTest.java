package com.slotmind.domain.model;

import com.slotmind.domain.exception.IllegalStateTransition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.slotmind.domain.model.SlotStatus.BOOKED;
import static com.slotmind.domain.model.SlotStatus.CANCELLED;
import static com.slotmind.domain.model.SlotStatus.OPEN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * P-05 — AC-DOM-02 / AC-DOM-05: slot availability is a two-way switch with one dead end.
 *
 * <p>Booking frees nothing, accepting frees the old slot, and a cancelled slot is gone for good —
 * that asymmetry is the whole point of the table.
 */
@DisplayName("AC-DOM-02 slot state machine")
class SlotStateMachineTest {

    @Test
    @DisplayName("AC-DOM-02 OPEN -> BOOKED -> OPEN passes, and OPEN -> CANCELLED / BOOKED -> CANCELLED pass")
    void legalTransitionsPass() {
        assertThat(OPEN.transitionTo(BOOKED)).isEqualTo(BOOKED);
        assertThat(BOOKED.transitionTo(OPEN)).isEqualTo(OPEN);
        assertThat(OPEN.transitionTo(CANCELLED)).isEqualTo(CANCELLED);
        assertThat(BOOKED.transitionTo(CANCELLED)).isEqualTo(CANCELLED);
    }

    @Test
    @DisplayName("AC-DOM-02 the slot machine allows exactly the four declared transitions and nothing else")
    void machineAllowsExactlyTheDeclaredTransitions() {
        assertThat(allowedPairs()).containsExactlyInAnyOrder(
                "OPEN->BOOKED",
                "OPEN->CANCELLED",
                "BOOKED->OPEN",
                "BOOKED->CANCELLED");
    }

    @Test
    @DisplayName("AC-DOM-05 CANCELLED -> OPEN throws IllegalStateTransition: a cancelled slot never comes back")
    void cancelledSlotCannotBeReopened() {
        assertThatThrownBy(() -> CANCELLED.transitionTo(OPEN))
                .isInstanceOf(IllegalStateTransition.class)
                .hasMessageContaining("Slot")
                .hasMessageContaining("CANCELLED")
                .hasMessageContaining("OPEN");

        assertThat(CANCELLED.allowedTransitions()).isEmpty();
        assertThat(BOOKED.transitionTo(OPEN)).isEqualTo(OPEN);
    }

    private Set<String> allowedPairs() {
        return Stream.of(SlotStatus.values())
                .flatMap(from -> Arrays.stream(SlotStatus.values())
                        .filter(from::canReach)
                        .map(to -> from + "->" + to))
                .collect(Collectors.toSet());
    }
}
