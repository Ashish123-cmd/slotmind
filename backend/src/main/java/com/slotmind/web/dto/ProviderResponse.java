package com.slotmind.web.dto;

import com.slotmind.domain.model.Provider;
import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.domain.model.Specialty;

/**
 * AC-API-05 / AC-API-06 — one row of the provider panel: four flat fields, no entity.
 *
 * <p>{@code Provider} happens to have no associations, so the mapping would be safe anyway; the DTO exists
 * so the panel's contract does not change the day a clinician grows an address, a room list or a
 * {@code @Version}.
 */
public record ProviderResponse(String id, String name, Specialty specialty, ProviderStatus status) {

    public static ProviderResponse from(Provider provider) {
        return new ProviderResponse(
                provider.getId(),
                provider.getName(),
                provider.getSpecialty(),
                provider.getStatus());
    }
}
