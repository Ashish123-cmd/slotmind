package com.slotmind.agent;

import com.slotmind.domain.model.TriggerReason;
import com.slotmind.service.SuggestService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AC-AGT-12 at the dispatcher's own boundary — no Spring, no database, an executor that runs inline.
 *
 * <p>This is where the two failure modes that a live demo actually hit are pinned down:
 *
 * <ul>
 *   <li><b>A colliding suggestion id.</b> Ids are minted as "highest + 1", so two triggers that overlap
 *       (a coordinator clicking twice, or the manual button racing the loop) can pick the same one. The
 *       loser's transaction rolls back cleanly, so the dispatcher retries instead of losing that patient —
 *       invisible-in-the-UI data loss is the one outcome the brief cannot tolerate.</li>
 *   <li><b>Any other failure.</b> Logged once, not retried, and the next appointment still gets its
 *       proposal.</li>
 * </ul>
 */
@DisplayName("AC-AGT-12 dispatcher isolation and id-collision retry")
class TriggerDispatcherTest {

    private static final TriggerReason OFFLINE = TriggerReason.PROVIDER_OFFLINE;

    private final SuggestService suggestService = mock(SuggestService.class);
    private final TriggerDispatcher dispatcher = new TriggerDispatcher(Runnable::run, suggestService);

    @Test
    @DisplayName("AC-AGT-12 a colliding suggestion id is retried instead of losing the appointment")
    void idCollisionIsRetried() {
        when(suggestService.suggestForTrigger("APT-001", OFFLINE))
                .thenThrow(new DataIntegrityViolationException("duplicate SUG-001"))
                .thenReturn(Optional.empty());

        dispatcher.dispatch(() -> new TriggerContext(OFFLINE, List.of("APT-001")));

        verify(suggestService, times(2)).suggestForTrigger("APT-001", OFFLINE);
    }

    @Test
    @DisplayName("AC-AGT-12 an unrelated failure is logged, not retried, and the batch continues")
    void unrelatedFailureIsNotRetried() {
        when(suggestService.suggestForTrigger("APT-001", OFFLINE))
                .thenThrow(new IllegalStateException("the strategy blew up"));
        when(suggestService.suggestForTrigger("APT-002", OFFLINE)).thenReturn(Optional.empty());

        dispatcher.dispatch(() -> new TriggerContext(OFFLINE, List.of("APT-001", "APT-002")));

        verify(suggestService, times(1)).suggestForTrigger("APT-001", OFFLINE);
        verify(suggestService).suggestForTrigger("APT-002", OFFLINE);
    }

    @Test
    @DisplayName("AC-AGT-02 an empty trigger never reaches the executor")
    void emptyContextSubmitsNothing() {
        dispatcher.dispatch(() -> new TriggerContext(OFFLINE, List.of()));

        verify(suggestService, never()).suggestForTrigger(any(), any());
        verify(suggestService, never()).suggest(any());
    }

    @Test
    @DisplayName("AC-AGT-12 a trigger whose ids cannot be resolved is abandoned, not thrown at the caller")
    void unresolvableTriggerIsAbandoned() {
        dispatcher.dispatch(() -> {
            throw new IllegalStateException("the fan-out query failed");
        });

        verify(suggestService, never()).suggestForTrigger(eq("APT-001"), any());
    }
}
