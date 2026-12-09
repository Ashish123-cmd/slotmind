package com.slotmind.scheduling.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.slotmind.ai.LlmGateway;
import com.slotmind.config.SchedulingProperties;
import com.slotmind.domain.model.AppointmentType;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.domain.model.Specialty;
import com.slotmind.domain.model.TriggerReason;
import com.slotmind.scheduling.ReassignmentCandidate;
import com.slotmind.scheduling.RescheduleRequest;
import com.slotmind.scheduling.ai.prompt.OfflinePrompt;
import com.slotmind.scheduling.ai.prompt.SlotCancelledPrompt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AC-AI-04..08 AI candidate safety")
class AiSchedulingStrategyTest {

    private final LocalDateTime now = LocalDateTime.of(2026, 12, 9, 8, 0);
    private final Provider own = new Provider("PRV-001", "Dr. Chen", Specialty.GENERAL, ProviderStatus.OFFLINE);
    private final Provider alternate = new Provider("PRV-004", "Dr. Verma", Specialty.GENERAL, ProviderStatus.BUSY);
    private final Slot current = new Slot("SLT-001", own, now.minusHours(1), 30, SlotStatus.BOOKED);
    private final Slot candidate = new Slot("SLT-005", alternate, now.plusHours(2), 30, SlotStatus.OPEN);
    private final RescheduleRequest request = new RescheduleRequest("APT-001", "Nina Alvarez",
            AppointmentType.URGENT, 30, own, current, TriggerReason.PROVIDER_OFFLINE,
            List.of(candidate), List.of(own, alternate));

    @Test
    @DisplayName("AC-AI-10 disabled AI does not call a configured gateway")
    void disabledAiReturnsEmptyWithoutCallingGateway() {
        AtomicInteger calls = new AtomicInteger();
        AiSchedulingStrategy strategy = strategy(prompt -> {
            calls.incrementAndGet();
            return Optional.of("{}");
        }, false);

        assertThat(strategy.recommend(request)).isEmpty();
        assertThat(calls).hasValue(0);
    }

    @Test
    @DisplayName("AC-AI-04 candidate slot id is required to match the supplied candidates")
    void rejectsUnknownOrNonCandidateSlot() {
        AiSchedulingStrategy strategy = strategy(
                prompt -> Optional.of(response("SLT-999", "PRV-004", 0.8)), true);

        assertThat(strategy.recommend(request)).isEmpty();
    }

    @Test
    @DisplayName("AC-AI-06 alternate must be the same-specialty available slot provider")
    void rejectsMismatchedAlternateProvider() {
        AiSchedulingStrategy strategy = strategy(
                prompt -> Optional.of(response("SLT-005", "PRV-002", 0.8)), true);

        assertThat(strategy.recommend(request)).isEmpty();
    }

    @Test
    @DisplayName("AC-AI-07 out-of-range confidence is clamped")
    void clampsConfidence() {
        AiSchedulingStrategy strategy = strategy(
                prompt -> Optional.of(response("SLT-005", "PRV-004", 4.2)), true);

        assertThat(strategy.recommend(request)).extracting(ReassignmentCandidate::getConfidence)
                .containsExactly(1.0);
    }

    @Test
    @DisplayName("AC-AI-08 gateway failures degrade to no AI candidate")
    void gatewayIOExceptionReturnsEmpty() {
        AiSchedulingStrategy strategy = strategy(prompt -> {
            throw new IOException("gateway unavailable");
        }, true);

        assertThat(strategy.recommend(request)).isEmpty();
    }

    private AiSchedulingStrategy strategy(LlmGateway gateway, boolean enabled) {
        SchedulingProperties properties = new SchedulingProperties();
        properties.getAi().setEnabled(enabled);
        return new AiSchedulingStrategy(gateway, new OfflinePrompt(), new SlotCancelledPrompt(),
                new LlmResponseParser(new ObjectMapper()), properties);
    }

    private String response(String slotId, String alternateProviderId, double confidence) {
        return "{\"slotId\":\"" + slotId + "\",\"alternateProviderId\":\""
                + alternateProviderId + "\",\"confidence\":" + confidence
                + ",\"reasoning\":\"An earlier visit is available.\"}";
    }
}
