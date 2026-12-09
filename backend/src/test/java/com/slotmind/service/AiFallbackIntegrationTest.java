package com.slotmind.service;

import com.slotmind.ai.LlmGateway;
import com.slotmind.ai.NoopLlmGateway;
import com.slotmind.config.SchedulingProperties;
import com.slotmind.domain.model.StrategyType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("AC-AI-10 / AC-AGT-09 safe AI fallback")
class AiFallbackIntegrationTest {

    @Autowired private LlmGateway gateway;
    @Autowired private SchedulingProperties schedulingProperties;
    @Autowired private SuggestService suggestService;
    @Autowired private JdbcTemplate jdbc;
    @PersistenceContext private EntityManager entityManager;

    @Test
    @DisplayName("AC-AI-10 no-op gateway exists and AI selection degrades to a rule suggestion")
    void missingLlmUsesRuleBasedSuggestion() throws IOException {
        assertThat(gateway).isInstanceOf(NoopLlmGateway.class);
        assertThat(gateway.complete("test prompt")).isEmpty();

        schedulingProperties.setStrategy(StrategyType.AI);
        try {
            var suggestion = suggestService.suggest("APT-001");

            assertThat(suggestion.getStrategyUsed()).isEqualTo(StrategyType.RULE_BASED);
            assertThat(suggestion.isDegraded()).isTrue();
            assertThat(suggestion.getRecommendedSlotId()).isEqualTo("SLT-005");
            entityManager.flush();
            assertThat(jdbc.queryForObject("select status from appointments where id='APT-001'", String.class))
                    .isEqualTo("RESCHEDULE_PENDING");
        } finally {
            schedulingProperties.setStrategy(StrategyType.RULE_BASED);
        }
    }
}
