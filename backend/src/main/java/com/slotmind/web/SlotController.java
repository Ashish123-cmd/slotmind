package com.slotmind.web;

import com.slotmind.domain.model.SlotStatus;
import com.slotmind.service.SlotService;
import com.slotmind.web.dto.SlotResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;

/**
 * P-11 — AC-API-05 slot panel endpoints plus {@code PATCH /slots/{id}/status} (AC-FND-03).
 * Paths are brief-verbatim (no {@code /api} prefix).
 */
@RestController
public class SlotController {

    private final SlotService slotService;

    public SlotController(SlotService slotService) {
        this.slotService = Objects.requireNonNull(slotService, "slotService");
    }

    @GetMapping("/slots")
    public List<SlotResponse> list(@RequestParam(required = false) String status,
                                   @RequestParam(required = false) String providerId) {
        return slotService.listSlots(status, providerId).stream()
                .map(SlotResponse::from)
                .toList();
    }

    @PatchMapping("/slots/{id}/status")
    public ResponseEntity<SlotResponse> patchStatus(@PathVariable String id,
                                                    @RequestBody SlotStatusRequest request) {
        SlotStatus status = request.validated().status();
        return ResponseEntity.ok(SlotResponse.from(slotService.patchStatus(id, status)));
    }

    /** Request body for {@code PATCH /slots/{id}/status}. */
    public record SlotStatusRequest(SlotStatus status) {

        public SlotStatusRequest validated() {
            if (status == null) {
                throw ValidationFailedException.of("status", "is required");
            }
            return this;
        }
    }
}