package com.slotmind.repository;

import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.Specialty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** AC-API-01/05 arrive in P-11; P-06 needs the mapping and assignment by id. */
public interface ProviderRepository extends JpaRepository<Provider, String> {

    List<Provider> findAllByOrderByIdAsc();

    List<Provider> findByStatusOrderByIdAsc(ProviderStatus status);

    @Query("select p.status from Provider p where p.id = :id")
    Optional<ProviderStatus> findStatusById(@Param("id") String id);

    @Query("select p.specialty from Provider p where p.id = :id")
    Optional<Specialty> findSpecialtyById(@Param("id") String id);
}
