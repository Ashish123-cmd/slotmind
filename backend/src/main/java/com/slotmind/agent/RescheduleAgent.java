package com.slotmind.agent;

import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.SlotStatus;
import com.slotmind.domain.model.TriggerReason;
import com.slotmind.event.ProviderStatusChangedEvent;
import com.slotmind.event.SlotStatusChangedEvent;
import com.slotmind.repository.AppointmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * AC-AGT-02…06, AC-AGT-11, AC-AGT-14 — the agentic re-schedule loop.
 *
 * <p><b>Two triggers, one loop (decision D-8).</b> The two listeners below are deliberately thin: each
 * turns its event into {@code (triggerReason, affectedAppointmentIds)} and calls the same private
 * {@link #handle(java.util.function.Supplier)}. The per-appointment work is identical, so duplicating the
 * fan-out would only be two places to forget a guard.
 *
 * <p><b>{@code AFTER_COMMIT} is the point of the class.</b> A status change that rolls back (an illegal
 * transition later in the same transaction, a failed second write) must not leave suggestions behind for
 * a world that never existed, so the listener is not even called until the commit succeeded (AC-AGT-11).
 *
 * <p><b>The listener carries no work of its own.</b> It hands a supplier to the dispatcher, and the
 * affected ids are resolved on the worker thread: nothing but a log line and a queue submission happens
 * on the request thread after commit, which is both the honest reading of AC-AGT-01 and the safe one —
 * the committing thread must not start new JPA work inside its own {@code AFTER_COMMIT} callback.
 *
 * <p><b>Only the states that matter.</b> {@code BUSY} is normal clinic load and triggers nothing
 * (AC-AGT-05, D-10); an offline clinician affects only appointments still {@code CONFIRMED} (AC-AGT-02),
 * while a cancelled slot also catches appointments already waiting for a decision — the desk still needs
 * a proposal for them (AC-AGT-08).
 */
@Component
public class RescheduleAgent {

    private static final Logger log = LoggerFactory.getLogger(RescheduleAgent.class);

    /** A cancelled slot with a live appointment: confirmed, or already awaiting a decision. */
    private static final List<AppointmentStatus> LIVE_ON_CANCELLED_SLOT = List.of(
            AppointmentStatus.CONFIRMED, AppointmentStatus.RESCHEDULE_PENDING);

    private final AppointmentRepository appointmentRepository;
    private final TriggerDispatcher dispatcher;

    public RescheduleAgent(AppointmentRepository appointmentRepository, TriggerDispatcher dispatcher) {
        this.appointmentRepository = Objects.requireNonNull(appointmentRepository, "appointmentRepository");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    }

    /** AC-AGT-02/04/05: a clinician going offline fans out over their still-confirmed appointments. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onProviderStatusChanged(ProviderStatusChangedEvent event) {
        Objects.requireNonNull(event, "event");
        if (event.newStatus() != ProviderStatus.OFFLINE) {
            log.debug("provider {} is now {} - no loop (D-10)", event.providerId(), event.newStatus());
            return;
        }
        log.info("provider {} went {} -> {}; fanning out", event.providerId(),
                event.previousStatus(), event.newStatus());
        handle(() -> new TriggerContext(TriggerReason.PROVIDER_OFFLINE,
                appointmentRepository.findIdsByProviderIdAndStatus(
                        event.providerId(), AppointmentStatus.CONFIRMED)));
    }

    /** AC-AGT-06: a cancelled slot reuses the same pipeline; an unbooked slot produces nothing. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSlotStatusChanged(SlotStatusChangedEvent event) {
        Objects.requireNonNull(event, "event");
        if (event.newStatus() != SlotStatus.CANCELLED) {
            return;
        }
        log.info("slot {} went {} -> {}; looking for affected appointments", event.slotId(),
                event.previousStatus(), event.newStatus());
        handle(() -> new TriggerContext(TriggerReason.SLOT_CANCELLED,
                appointmentRepository.findIdsBySlotIdAndStatusIn(event.slotId(), LIVE_ON_CANCELLED_SLOT)));
    }

    /**
     * The single shared handler both triggers feed (Design Depth AGT-1). Keeping the fan-out here is what
     * makes "two triggers, one loop" a fact a test can point at rather than a claim in a document.
     */
    private void handle(Supplier<TriggerContext> contextFactory) {
        dispatcher.dispatch(contextFactory);
    }
}
