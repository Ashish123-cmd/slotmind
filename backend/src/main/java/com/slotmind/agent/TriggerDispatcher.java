package com.slotmind.agent;

import com.slotmind.domain.model.RescheduleSuggestion;
import com.slotmind.domain.model.TriggerReason;
import com.slotmind.service.SuggestService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskExecutor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * AC-AGT-01 and AC-AGT-12 — hands a {@link TriggerContext} to the injected executor and survives a bad
 * appointment.
 *
 * <p>Three guarantees live here, and all of them are why this is a separate collaborator rather than three
 * lines inside the listener:
 *
 * <ol>
 *   <li><b>The HTTP request never waits for re-scheduling.</b> The listener runs on the request thread at
 *       {@code AFTER_COMMIT}; the fan-out is submitted to the {@code TaskExecutor} bean. The executor is
 *       injected <em>by type</em>: production contributes exactly one ({@code AsyncConfig}), and a test
 *       contributes a deterministic {@code @Primary} one, so AC-FND-06 is a matter of which bean is
 *       primary rather than of bean-definition ordering.</li>
 *   <li><b>The request thread does no database work after commit.</b> Even the "which appointments are
 *       affected?" query runs on the worker, which is why the context arrives as a supplier. Beginning a
 *       read in the committing thread's {@code AFTER_COMMIT} callback would reuse the transaction
 *       resources the outer commit is still finishing — and it is measurable latency the desk pays for
 *       nothing (AC-AGT-01).</li>
 *   <li><b>One failure cannot abort the batch.</b> Each appointment is processed in its own transaction
 *       and its own {@code try/catch}; the log names the appointment, and the remaining patients still
 *       get a proposal (AC-AGT-12). A strategy that throws for APT-001 must not silently drop APT-002.</li>
 * </ol>
 *
 * <p>Nothing here is transactional on purpose: the transaction boundary belongs to
 * {@link SuggestService#suggestForTrigger}, so the appointment's move to {@code RESCHEDULE_PENDING} and
 * its suggestion are committed together (AC-AGT-03) — and rolled back together if that one appointment
 * fails.
 */
@Component
public class TriggerDispatcher {

    private static final Logger log = LoggerFactory.getLogger(TriggerDispatcher.class);

    /** Bounded on purpose: a persistent constraint problem must not become an infinite retry loop. */
    private static final int MAX_ID_ATTEMPTS = 3;

    private final TaskExecutor taskExecutor;
    private final SuggestService suggestService;

    public TriggerDispatcher(TaskExecutor taskExecutor, SuggestService suggestService) {
        this.taskExecutor = Objects.requireNonNull(taskExecutor, "taskExecutor");
        this.suggestService = Objects.requireNonNull(suggestService, "suggestService");
    }

    /**
     * Submits the fan-out and returns immediately. The supplier is evaluated <em>on the worker</em>, so
     * the committed state is read after the response is already on its way back.
     */
    public void dispatch(Supplier<TriggerContext> contextFactory) {
        Objects.requireNonNull(contextFactory, "contextFactory");
        taskExecutor.execute(() -> {
            TriggerContext context;
            try {
                context = contextFactory.get();
            } catch (RuntimeException ex) {
                log.error("agent could not resolve the affected appointments; nothing was re-scheduled", ex);
                return;
            }
            if (context.isEmpty()) {
                log.debug("no affected appointments for {}", context.reason());
                return;
            }
            runBatch(context);
        });
    }

    private void runBatch(TriggerContext context) {
        for (String appointmentId : context.appointmentIds()) {
            processOne(context.reason(), appointmentId);
        }
    }

    /**
     * AC-AGT-12 — one appointment, isolated.
     *
     * <p>The retry is for one specific, expected collision: suggestion ids are minted as "highest + 1",
     * so two fan-outs that overlap (a coordinator setting a clinician offline while the previous batch is
     * still running, or a manual suggest racing the loop) can choose the same id. The loser's transaction
     * rolls back cleanly, so re-running it in a fresh transaction is safe and costs one round trip —
     * infinitely better than dropping that patient because of an id counter. Any other failure is logged
     * once and the batch moves on.
     */
    private void processOne(TriggerReason triggerReason, String appointmentId) {
        for (int attempt = 1; attempt <= MAX_ID_ATTEMPTS; attempt++) {
            try {
                suggestService.suggestForTrigger(appointmentId, triggerReason)
                        .ifPresent(suggestion -> logCreated(triggerReason, suggestion));
                return;
            } catch (DataIntegrityViolationException ex) {
                if (attempt == MAX_ID_ATTEMPTS) {
                    log.error("agent gave up on appointment {} after {} because suggestion ids kept colliding",
                            appointmentId, triggerReason, ex);
                    return;
                }
                log.warn("suggestion id collided while re-scheduling {} after {}; retrying ({}/{})",
                        appointmentId, triggerReason, attempt, MAX_ID_ATTEMPTS);
            } catch (RuntimeException ex) {
                log.error("agent could not re-schedule appointment {} after {}; continuing the batch",
                        appointmentId, triggerReason, ex);
                return;
            }
        }
    }

    private static void logCreated(TriggerReason triggerReason, RescheduleSuggestion suggestion) {
        log.info("agent created {} for appointment {} after {}", suggestion.getId(),
                suggestion.getAppointmentId(), triggerReason);
    }
}

