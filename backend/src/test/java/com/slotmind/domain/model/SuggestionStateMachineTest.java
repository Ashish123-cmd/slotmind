package com.slotmind.domain.model;

import com.slotmind.domain.exception.IllegalStateTransition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.slotmind.domain.model.SuggestionStatus.ACCEPTED;
import static com.slotmind.domain.model.SuggestionStatus.PENDING;
import static com.slotmind.domain.model.SuggestionStatus.REJECTED;
import static com.slotmind.domain.model.SuggestionStatus.SUPERSEDED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * P-05 — AC-DOM-04 / AC-DOM-05: a suggestion leaves PENDING exactly once and never returns.
 *
 * <p>The three terminal outcomes are the safety net for the desk: accepting one suggestion supersedes
 * its siblings (D-7), and a decided suggestion can never be re-decided — which is what makes a second
 * click on "Accept" a 409 instead of a second slot mutation.
 */
@DisplayName("AC-DOM-04 suggestion state machine")
class SuggestionStateMachineTest {

    @Test
    @DisplayName("AC-DOM-04 PENDING -> ACCEPTED, PENDING -> REJECTED and PENDING -> SUPERSEDED all pass")
    void legalTransitionsPass() {
        assertThat(PENDING.transitionTo(ACCEPTED)).isEqualTo(ACCEPTED);
        assertThat(PENDING.transitionTo(REJECTED)).isEqualTo(REJECTED);
        assertThat(PENDING.transitionTo(SUPERSEDED)).isEqualTo(SUPERSEDED);
    }

    @Test
    @DisplayName("AC-DOM-04 the suggestion machine allows exactly the three declared transitions and nothing else")
    void machineAllowsExactlyTheDeclaredTransitions() {
        assertThat(allowedPairs()).containsExactlyInAnyOrder(
                "PENDING->ACCEPTED",
                "PENDING->REJECTED",
                "PENDING->SUPERSEDED");
    }

    @Test
    @DisplayName("AC-DOM-04 ACCEPTED, REJECTED and SUPERSEDED are terminal")
    void decidedSuggestionsAreTerminal() {
        assertThat(ACCEPTED.allowedTransitions()).isEmpty();
        assertThat(REJECTED.allowedTransitions()).isEmpty();
        assertThat(SUPERSEDED.allowedTransitions()).isEmpty();
    }

    @Test
    @DisplayName("AC-DOM-05 ACCEPTED -> REJECTED throws IllegalStateTransition and the decision stands")
    void acceptedSuggestionCannotBeRejected() {
        assertThatThrownBy(() -> ACCEPTED.transitionTo(REJECTED))
                .isInstanceOf(IllegalStateTransition.class)
                .hasMessageContaining("Suggestion")
                .hasMessageContaining("ACCEPTED")
                .hasMessageContaining("REJECTED");

        assertThat(ACCEPTED.canReach(PENDING)).isFalse();
        assertThat(PENDING.transitionTo(REJECTED)).isEqualTo(REJECTED);
    }

    private Set<String> allowedPairs() {
        return Stream.of(SuggestionStatus.values())
                .flatMap(from -> Arrays.stream(SuggestionStatus.values())
                        .filter(from::canReach)
                        .map(to -> from + "->" + to))
                .collect(Collectors.toSet());
    }
}
