package com.slotmind.domain.model;

import com.slotmind.domain.exception.IllegalStateTransition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.slotmind.domain.model.ProviderStatus.AVAILABLE;
import static com.slotmind.domain.model.ProviderStatus.BUSY;
import static com.slotmind.domain.model.ProviderStatus.OFFLINE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * P-05 — AC-DOM-03 / AC-DOM-05: provider availability, including the one-way trip out of OFFLINE.
 *
 * <p>{@code BUSY} must stay a legal destination from {@code AVAILABLE} (a clinician can be pulled into
 * another room) while {@code OFFLINE} is the trigger the agentic loop listens for — so the difference
 * between the two is a domain rule, not an endpoint convention (decision D-10).
 */
@DisplayName("AC-DOM-03 provider state machine")
class ProviderStateMachineTest {

    @Test
    @DisplayName("AC-DOM-03 AVAILABLE -> BUSY -> AVAILABLE and AVAILABLE -> OFFLINE -> AVAILABLE pass")
    void legalTransitionsPass() {
        assertThat(AVAILABLE.transitionTo(BUSY)).isEqualTo(BUSY);
        assertThat(BUSY.transitionTo(AVAILABLE)).isEqualTo(AVAILABLE);
        assertThat(AVAILABLE.transitionTo(OFFLINE)).isEqualTo(OFFLINE);
        assertThat(BUSY.transitionTo(OFFLINE)).isEqualTo(OFFLINE);
        assertThat(OFFLINE.transitionTo(AVAILABLE)).isEqualTo(AVAILABLE);
    }

    @Test
    @DisplayName("AC-DOM-03 the provider machine allows exactly the five declared transitions and nothing else")
    void machineAllowsExactlyTheDeclaredTransitions() {
        assertThat(allowedPairs()).containsExactlyInAnyOrder(
                "AVAILABLE->BUSY",
                "AVAILABLE->OFFLINE",
                "BUSY->AVAILABLE",
                "BUSY->OFFLINE",
                "OFFLINE->AVAILABLE");
    }

    @Test
    @DisplayName("AC-DOM-05 OFFLINE -> BUSY throws IllegalStateTransition: an offline clinician must be brought back to AVAILABLE first")
    void offlineProviderCannotBecomeBusy() {
        assertThatThrownBy(() -> OFFLINE.transitionTo(BUSY))
                .isInstanceOf(IllegalStateTransition.class)
                .hasMessageContaining("Provider")
                .hasMessageContaining("OFFLINE")
                .hasMessageContaining("BUSY");

        assertThat(OFFLINE.allowedTransitions()).containsExactly(AVAILABLE);
        assertThat(OFFLINE.transitionTo(AVAILABLE)).isEqualTo(AVAILABLE);
    }

    private Set<String> allowedPairs() {
        return Stream.of(ProviderStatus.values())
                .flatMap(from -> Arrays.stream(ProviderStatus.values())
                        .filter(from::canReach)
                        .map(to -> from + "->" + to))
                .collect(Collectors.toSet());
    }
}
