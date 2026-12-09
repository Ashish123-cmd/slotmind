package com.slotmind.repository;

import com.slotmind.domain.model.Appointment;
import com.slotmind.domain.model.AppointmentStatus;
import com.slotmind.domain.model.AppointmentType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Filtered reads (AC-DOM-12) and the id minting P-07 needs. */
public interface AppointmentRepository extends JpaRepository<Appointment, String> {

    /** Used by {@code AppointmentService} to mint the next {@code APT-nnn} id (P-07). */
    Optional<Appointment> findTopByOrderByIdDesc();

    @Query("""
            select a from Appointment a
              join fetch a.provider
              join fetch a.slot
             where a.id = :id
            """)
    Optional<Appointment> findDetailedById(@Param("id") String id);

    /**
     * AC-DOM-12 — the single query behind {@code GET /appointments}: every filter is optional and they
     * compose. One derived-query name per combination would need seven methods ({@code findByStatus},
     * {@code findByStatusAndProviderId}, …), each of them another place to forget a case.
     *
     * <p><strong>The fetch joins are not an optimisation.</strong> The controller maps these rows to
     * {@code AppointmentResponse} <em>after</em> this transaction has closed ({@code open-in-view: false}),
     * so a lazy {@code provider}/{@code slot} proxy would throw there instead of yielding an id. Fetching
     * them here makes "render as ids only" (AC-API-06) a plain field read, and removes the N+1 a list
     * endpoint would otherwise pay.
     *
     * <p>Ordering is {@code createdAt ASC, id ASC}: the desk works oldest-first (as AC-API-04 asks of
     * suggestions), and {@code id} makes the order total, so two calls over equal data return an
     * identical list — no {@code HashSet} iteration leakage.
     */
    @Query("""
            select a from Appointment a
              join fetch a.provider p
              join fetch a.slot
             where (:status is null or a.status = :status)
               and (:providerId is null or p.id = :providerId)
               and (:type is null or a.appointmentType = :type)
             order by a.createdAt asc, a.id asc
            """)
    List<Appointment> search(@Param("status") AppointmentStatus status,
                             @Param("providerId") String providerId,
                             @Param("type") AppointmentType type);

    /**
     * AC-AGT-02 — the offline fan-out: which of this clinician's appointments are still {@code CONFIRMED}?
     *
     * <p>Returns ids, not entities. The caller is an {@code AFTER_COMMIT} listener whose transaction has
     * already committed, so it has no right to a managed entity; and the per-appointment work re-reads
     * the aggregate inside its own transaction anyway. Ordering is {@code createdAt ASC, id ASC} so a
     * batch is reproducible and the desk's oldest patient is processed first.
     */
    @Query("""
            select a.id from Appointment a
             where a.provider.id = :providerId
               and a.status = :status
             order by a.createdAt asc, a.id asc
            """)
    List<String> findIdsByProviderIdAndStatus(@Param("providerId") String providerId,
                                              @Param("status") AppointmentStatus status);

    /**
     * AC-AGT-06 — the slot-cancelled fan-out. A live appointment on the cancelled slot may already be
     * waiting for a decision ({@code RESCHEDULE_PENDING}) when the slot dies underneath it, so the caller
     * passes every status that still needs a home.
     */
    @Query("""
            select a.id from Appointment a
             where a.slot.id = :slotId
               and a.status in :statuses
             order by a.createdAt asc, a.id asc
            """)
    List<String> findIdsBySlotIdAndStatusIn(@Param("slotId") String slotId,
                                            @Param("statuses") Collection<AppointmentStatus> statuses);
}
