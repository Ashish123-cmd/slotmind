package com.slotmind.repository;

import com.slotmind.domain.model.Slot;
import com.slotmind.domain.model.SlotStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * P-06 owns the {@code @Version} behaviour this repository exposes (AC-DOM-11): a {@code save} of a
 * stale slot is rejected by the database, which is what turns a double-booking into a 409 later.
 * P-11 adds the filtered list queries the slot panel needs (AC-API-05).
 */
public interface SlotRepository extends JpaRepository<Slot, String> {

    List<Slot> findByStatusOrderByStartTimeAsc(SlotStatus status);

    List<Slot> findByProviderIdOrderByStartTimeAsc(String providerId);

    List<Slot> findByStatusAndProviderIdOrderByStartTimeAsc(SlotStatus status, String providerId);

    @Query("select s from Slot s join fetch s.provider order by s.startTime asc, s.id asc")
    List<Slot> findAllWithProviderOrderByStartTimeAsc();

    @Query("select s.status from Slot s where s.id = :id")
    Optional<SlotStatus> findStatusById(@Param("id") String id);
}
