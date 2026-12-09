package com.slotmind.scheduling.ai;

import com.slotmind.ai.LlmGateway;
import com.slotmind.config.SchedulingProperties;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.StrategyType;
import com.slotmind.domain.model.TriggerReason;
import com.slotmind.scheduling.ReassignmentCandidate;
import com.slotmind.scheduling.RescheduleRequest;
import com.slotmind.scheduling.SchedulingStrategy;
import com.slotmind.scheduling.ai.prompt.OfflinePrompt;
import com.slotmind.scheduling.ai.prompt.SlotCancelledPrompt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

@Component
public class AiSchedulingStrategy implements SchedulingStrategy {

    private static final Logger log = LoggerFactory.getLogger(AiSchedulingStrategy.class);
    private static final int MAX_LOGGED_RESPONSE_LENGTH = 500;

    private final LlmGateway gateway;
    private final OfflinePrompt offlinePrompt;
    private final SlotCancelledPrompt slotCancelledPrompt;
    private final LlmResponseParser responseParser;
    private final SchedulingProperties schedulingProperties;

    public AiSchedulingStrategy(LlmGateway gateway, OfflinePrompt offlinePrompt,
                                SlotCancelledPrompt slotCancelledPrompt,
                                LlmResponseParser responseParser,
                                SchedulingProperties schedulingProperties) {
        this.gateway = gateway;
        this.offlinePrompt = offlinePrompt;
        this.slotCancelledPrompt = slotCancelledPrompt;
        this.responseParser = responseParser;
        this.schedulingProperties = schedulingProperties;
    }

    @Override
    public StrategyType type() {
        return StrategyType.AI;
    }

    @Override
    public List<ReassignmentCandidate> recommend(RescheduleRequest request) {
        if (!schedulingProperties.getAi().isEnabled()) {
            return List.of();
        }
        String prompt = request.getTriggerReason() == TriggerReason.PROVIDER_OFFLINE
                ? offlinePrompt.build(request)
                : slotCancelledPrompt.build(request);
        Optional<String> response;
        try {
            response = gateway.complete(prompt);
        } catch (IOException | RuntimeException ex) {
            log.warn("AI scheduling gateway failed; returning no AI candidate: {}", ex.toString());
            return List.of();
        }
        if (response == null || response.isEmpty()) {
            return List.of();
        }

        Optional<AiRecommendation> parsed = responseParser.parse(response.get());
        if (parsed.isEmpty()) {
            log.warn("AI scheduling response was malformed; response={}", truncate(response.get()));
            return List.of();
        }

        Optional<ReassignmentCandidate> candidate = toCandidate(parsed.get(), request);
        if (candidate.isEmpty()) {
            log.warn("AI scheduling response did not match the candidate contract; response={}",
                    truncate(response.get()));
            return List.of();
        }
        return List.of(candidate.get());
    }

    private Optional<ReassignmentCandidate> toCandidate(AiRecommendation recommendation,
                                                        RescheduleRequest request) {
        var slot = request.getCandidateSlots().stream()
                .filter(candidate -> candidate.getId().equals(recommendation.slotId()))
                .findFirst()
                .orElse(null);
        if (slot == null) {
            return Optional.empty();
        }

        Provider selectedProvider = slot.getProvider();
        Provider rosterProvider = request.getProviderRoster().stream()
                .filter(provider -> provider.getId().equals(selectedProvider.getId()))
                .findFirst()
                .orElse(null);
        if (rosterProvider == null || rosterProvider.getStatus() == ProviderStatus.OFFLINE
                || rosterProvider.getSpecialty() != request.getCurrentProvider().getSpecialty()) {
            return Optional.empty();
        }
        if (recommendation.alternateProviderId() != null
                && !recommendation.alternateProviderId().equals(selectedProvider.getId())) {
            return Optional.empty();
        }

        boolean sameProvider = selectedProvider.getId().equals(request.getCurrentProvider().getId());
        if (recommendation.alternateProviderId() != null && sameProvider) {
            return Optional.empty();
        }
        return Optional.of(new ReassignmentCandidate(slot.getId(), selectedProvider.getId(),
                sameProvider, !sameProvider, ReassignmentCandidate.clamp(recommendation.confidence()),
                recommendation.reasoning(), slot.getStartTime()));
    }

    private static String truncate(String response) {
        return response.length() <= MAX_LOGGED_RESPONSE_LENGTH
                ? response
                : response.substring(0, MAX_LOGGED_RESPONSE_LENGTH) + "...";
    }
}
