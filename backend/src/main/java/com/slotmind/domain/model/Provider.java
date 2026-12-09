package com.slotmind.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;

/**
 * A clinician (table {@code providers}, Addendum A).
 *
 * <p>Status changes go through the state machine (AC-DOM-03), so an entity can never hold a state the
 * domain says is unreachable — e.g. {@code OFFLINE -> BUSY} is rejected by the aggregate itself, not by
 * a controller. Enums are stored as {@code STRING} so the H2 console and a raw {@code select} stay
 * readable during the demo.
 */
@Entity
@Table(name = "providers")
public class Provider {

    @Id
    @Column(name = "id", length = 16, nullable = false)
    private String id;

    @Column(name = "name", length = 100, nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "specialty", length = 32, nullable = false)
    private Specialty specialty;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16, nullable = false)
    private ProviderStatus status;

    protected Provider() {
        // for JPA
    }

    public Provider(String id, String name, Specialty specialty, ProviderStatus status) {
        this.id = Objects.requireNonNull(id, "provider id");
        this.name = Objects.requireNonNull(name, "provider name");
        this.specialty = Objects.requireNonNull(specialty, "provider specialty");
        this.status = Objects.requireNonNull(status, "provider status");
    }

    /** AC-DOM-03 / AC-DOM-05: throws {@code IllegalStateTransition} instead of assigning an illegal state. */
    public void changeStatus(ProviderStatus target) {
        this.status = this.status.transitionTo(target);
    }

    /** AC-ENG-06: an offline clinician is the only one that drops out of the candidate list. */
    public boolean isOffline() {
        return status == ProviderStatus.OFFLINE;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Specialty getSpecialty() {
        return specialty;
    }

    public ProviderStatus getStatus() {
        return status;
    }

    @Override
    public String toString() {
        return "Provider[" + id + " " + name + " " + specialty + " " + status + "]";
    }
}
