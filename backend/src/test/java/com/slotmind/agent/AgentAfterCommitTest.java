package com.slotmind.agent;

import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.service.ProviderService;
import com.slotmind.support.AgentLoopTestSupport;
import com.slotmind.support.SynchronousTaskExecutorTestConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * P-23 — AC-AGT-11: the loop is bound to the <em>commit</em>, not to the call.
 *
 * <p>This test cannot be {@code @Transactional}: it needs a real transaction whose outcome it controls, so
 * it drives {@link ProviderService} through a {@link TransactionTemplate} and throws after the status has
 * already changed. If the listener were a plain {@code @EventListener}, the suggestions would exist for an
 * offline clinician who never went offline — the worst possible failure in front of a judge.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(SynchronousTaskExecutorTestConfig.class)
@DisplayName("AC-AGT-11 the loop runs only after commit")
class AgentAfterCommitTest extends AgentLoopTestSupport {

    @Autowired
    private ProviderService providerService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("AC-AGT-11 a rolled-back status change keeps the provider available and creates nothing")
    void rolledBackStatusChangeDoesNotTriggerTheLoop() {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            providerService.patchStatus("PRV-001", ProviderStatus.OFFLINE);
            throw new IllegalStateException("demonstrate a rollback after the status change");
        })).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("demonstrate a rollback");

        assertThat(providerStatus("PRV-001")).isEqualTo("AVAILABLE");
        assertThat(suggestionCount()).isZero();
        assertThat(appointmentStatus("APT-001")).isEqualTo("CONFIRMED");
    }
}
