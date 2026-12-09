package com.slotmind.service;

import com.slotmind.domain.exception.IllegalStateTransition;
import com.slotmind.domain.exception.ResourceNotFound;
import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.event.ProviderStatusChangedEvent;
import com.slotmind.repository.ProviderRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * P-11 — provider panel: list providers (AC-API-05) and flip a provider's status
 * through the state machine (AC-API-01/02).
 *
 * <p>P-22 — the status change is also the loop's trigger. The event is published inside the same
 * transaction as the write, and the listener runs only {@code AFTER_COMMIT} (AC-AGT-11), so a rolled-back
 * status change cannot leave suggestions behind. An unknown id throws before anything is published
 * (AC-AGT-14).
 */
@Service
public class ProviderService {

    private final ProviderRepository providerRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ProviderService(ProviderRepository providerRepository, ApplicationEventPublisher eventPublisher) {
        this.providerRepository = Objects.requireNonNull(providerRepository, "providerRepository");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher");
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
        ProviderStatus previous = provider.getStatus();
        provider.changeStatus(status);
        Provider saved = providerRepository.saveAndFlush(provider);
        eventPublisher.publishEvent(new ProviderStatusChangedEvent(saved.getId(), previous, saved.getStatus()));
        return saved;
    }
}
