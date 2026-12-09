package com.slotmind.web;

import com.slotmind.domain.model.ProviderStatus;
import com.slotmind.service.ProviderService;
import com.slotmind.web.dto.ProviderResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;

/**
 * P-11 — AC-API-01/02/05 provider panel endpoints: {@code GET /providers} and
 * {@code PATCH /providers/{id}/status}. Path is brief-verbatim (no {@code /api} prefix).
 */
@RestController
public class ProviderController {

    private final ProviderService providerService;

    public ProviderController(ProviderService providerService) {
        this.providerService = Objects.requireNonNull(providerService, "providerService");
    }

    @GetMapping("/providers")
    public List<ProviderResponse> list(@RequestParam(required = false) String status) {
        return providerService.listProviders(status).stream()
                .map(ProviderResponse::from)
                .toList();
    }

    @PatchMapping("/providers/{id}/status")
    public ResponseEntity<ProviderResponse> patchStatus(@PathVariable String id,
                                                        @RequestBody ProviderStatusRequest request) {
        ProviderStatus status = request.validated().status();
        return ResponseEntity.ok(ProviderResponse.from(providerService.patchStatus(id, status)));
    }

    /** Request body for {@code PATCH /providers/{id}/status}. */
    public record ProviderStatusRequest(ProviderStatus status) {

        public ProviderStatusRequest validated() {
            if (status == null) {
                throw ValidationFailedException.of("status", "is required");
            }
            return this;
        }
    }
}