package com.slotmind.service;

import com.slotmind.domain.exception.IllegalStateTransition;
import com.slotmind.domain.exception.ResourceNotFound;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.repository.ProviderRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * P-11 — provider panel: list providers (AC-API-05) and flip a provider's status
 * through the state machine (AC-API-01/02).
 */
@Service
public class ProviderService {

    private final ProviderRepository providerRepository;

    public ProviderService(ProviderRepository providerRepository) {
        this.providerRepository = Objects.requireNonNull(providerRepository, "providerRepository");
    }

    @Transactional(readOnly = true)
    public List<Provider> listProviders(String status) {
        if (status == null || status.isBlank()) {
            return providerRepository.findAll(Sort.by("id"));
        }
        return providerRepository.findByStatusOrderByIdAsc(ProviderStatus.valueOf(status.toUpperCase()));
    }

    @Transactional
    public Provider patchStatus(String id, ProviderStatus status) {
        Provider provider = providerRepository.findById(id)
                .orElseThrow(() -> ResourceNotFound.provider(id));
        provider.changeStatus(status);
        return providerRepository.saveAndFlush(provider);
    }
}
