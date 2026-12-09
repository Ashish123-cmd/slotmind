package com.slotmind.repository;

import com.slotmind.domain.model.Provider;
import org.springframework.data.jpa.repository.JpaRepository;

/** AC-API-01/05 arrive in P-11; P-06 needs the mapping and assignment by id. */
public interface ProviderRepository extends JpaRepository<Provider, String> {
}
