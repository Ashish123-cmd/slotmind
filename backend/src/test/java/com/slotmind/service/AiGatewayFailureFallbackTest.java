package com.slotmind.service;

import com.slotmind.ai.LlmGateway;
import com.slotmind.config.SchedulingProperties;
import com.slotmind.domain.model.StrategyType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("AC-AI-08 / AC-AGT-09 AI failure fallback")
class AiGatewayFailureFallbackTest {

    @MockitoBean private LlmGateway gateway;
    @Autowired private SchedulingProperties schedulingProperties;
    @Autowired private SuggestService suggestService;

    @Test
    @DisplayName("AC-AI-08 / AC-AGT-09 gateway failure persists a degraded rule suggestion")
    void gatewayFailureUsesRuleBasedRecommendation() throws IOException {
        when(gateway.complete(anyString())).thenThrow(new IOException("temporary gateway failure"));
        schedulingProperties.setStrategy(StrategyType.AI);
        schedulingProperties.getAi().setEnabled(true);

        try {
            var suggestion = suggestService.suggest("APT-001");

            assertThat(suggestion.getStrategyUsed()).isEqualTo(StrategyType.RULE_BASED);
            assertThat(suggestion.isDegraded()).isTrue();
            assertThat(suggestion.getRecommendedSlotId()).isEqualTo("SLT-005");
        } finally {
            schedulingProperties.setStrategy(StrategyType.RULE_BASED);
            schedulingProperties.getAi().setEnabled(false);
        }
    }

    @Test
    @DisplayName("AC-AI-04..09 a valid AI result is checked, sanitized and persisted as AI")
    void validAiRecommendationIsValidatedBeforePersistence() throws IOException {
        when(gateway.complete(anyString())).thenReturn(Optional.of(
                "{\"slotId\":\"SLT-005\",\"alternateProviderId\":\"PRV-004\",\"confidence\":0.92,"
                        + "\"reasoning\":\"APT-001 can move after PROVIDER_OFFLINE. Dr. Verma can provide "
                        + "the same care at this appointment time.\"}"));
        schedulingProperties.setStrategy(StrategyType.AI);
        schedulingProperties.getAi().setEnabled(true);

        try {
            var suggestion = suggestService.suggest("APT-001");

            assertThat(suggestion.getStrategyUsed()).isEqualTo(StrategyType.AI);
            assertThat(suggestion.isDegraded()).isFalse();
            assertThat(suggestion.getConfidence()).isEqualTo(0.92);
            assertThat(suggestion.getReasoning()).hasSizeBetween(40, 400)
                    .doesNotContain("APT-001", "PRV-004", "SLT-005",
                            "PROVIDER_OFFLINE", "RESCHEDULE_PENDING");
        } finally {
            schedulingProperties.setStrategy(StrategyType.RULE_BASED);
            schedulingProperties.getAi().setEnabled(false);
        }
    }
}
