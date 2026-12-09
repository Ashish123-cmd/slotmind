package com.slotmind.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * A bookable half hour (table {@code slots}, Addendum A).
 *
 * <p><strong>{@code @Version} is the heart of the brief.</strong> Two suggestions may point at the same
 * free slot (Addendum A guarantees it: only {@code SLT-004} and {@code SLT-005} are open). Accepting is
 * a plain read-modify-write, so without a version column the second accept would silently double-book.
 * With it, the losing transaction's {@code UPDATE} matches no rows and surfaces as
 * {@link org.springframework.dao.OptimisticLockingFailureException}, which the API turns into a 409
 * (AC-DOM-11, AC-CONC-02, AC-CONC-03, AC-CONC-09).
 *
 * <p>The {@code provider} association is lazy: a slot is often read just to check its status, and a
 * DTO layer (AC-API-06) is what exposes the provider id to the UI.
 */
@Entity
@Table(name = "slots")
public class Slot {

    @Id
    @Column(name = "id", length = 16, nullable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_id", nullable = false)
    private Provider provider;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16, nullable = false)
    private SlotStatus status;

    /** Managed by Hibernate; seeded slots start at 0. Never assign this by hand. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Slot() {
        // for JPA
    }

    public Slot(String id, Provider provider, LocalDateTime startTime, int durationMinutes, SlotStatus status) {
        this.id = Objects.requireNonNull(id, "slot id");
        this.provider = Objects.requireNonNull(provider, "slot provider");
        this.startTime = Objects.requireNonNull(startTime, "slot start time");
        this.durationMinutes = durationMinutes;
        this.status = Objects.requireNonNull(status, "slot status");
    }

    /** AC-DOM-02 / AC-DOM-05: the table decides, so a cancelled slot can never be reopened. */
    public void changeStatus(SlotStatus target) {
        this.status = this.status.transitionTo(target);
    }

    public boolean isOpen() {
        return status == SlotStatus.OPEN;
    }

    public String getId() {
        return id;
    }

    public Provider getProvider() {
        return provider;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public SlotStatus getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }

    @Override
    public String toString() {
        return "Slot[" + id + " " + startTime + " " + status + " v" + version + "]";
    }
}
