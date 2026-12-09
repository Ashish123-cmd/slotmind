package com.slotmind.repository;

import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** AC-API-01/05 arrive in P-11; P-06 needs the mapping and assignment by id. */
public interface ProviderRepository extends JpaRepository<Provider, String> {

    List<Provider> findAllByOrderByIdAsc();

    List<Provider> findByStatusOrderByIdAsc(ProviderStatus status);
}
