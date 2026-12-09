package com.slotmind.web.dto;

import java.time.Instant;

/**
 * AC-FND-04 — the one and only error shape SlotMind ever returns:
 *
 * <pre>{ "timestamp", "status", "code", "message", "path" }</pre>
 *
 * <p>{@code code} is machine-readable on purpose (the UI branches on it, never on {@code message}),
 * and {@code message} is human-readable but never carries a stack trace or an internal class name.
 */
public record ApiError(Instant timestamp, int status, String code, String message, String path) {

    public static ApiError of(int status, String code, String message, String path) {
        return new ApiError(Instant.now(), status, code, message, path);
    }
}
