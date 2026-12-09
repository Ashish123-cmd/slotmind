package com.slotmind.repository;

import com.slotmind.domain.model.Slot;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * P-06 owns the {@code @Version} behaviour this repository exposes (AC-DOM-11): a {@code save} of a
 * stale slot is rejected by the database, which is what turns a double-booking into a 409 later.
 */
public interface SlotRepository extends JpaRepository<Slot, String> {
}
