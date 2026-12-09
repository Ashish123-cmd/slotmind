package com.slotmind.web.dto;

import com.slotmind.domain.model.Slot;

import java.time.LocalDateTime;

/**
 * AC-API-05 / AC-API-06 — one row of the slot panel: five flat fields,
 * the provider rendered as an id only.
 */
public record SlotResponse(String id, String providerId, com.slotmind.domain.model.SlotStatus status,
                           int durationMinutes, LocalDateTime startTime) {

    public static SlotResponse from(Slot slot) {
        return new SlotResponse(
                slot.getId(),
                slot.getProvider().getId(),
                slot.getStatus(),
                slot.getDurationMinutes(),
                slot.getStartTime());
    }
}