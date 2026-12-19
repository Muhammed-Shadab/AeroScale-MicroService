package com.inventory.exception;

/**
 * Uniform error body returned by {@link GlobalExceptionHandler}.
 */
public record ApiError(
        String timestamp,
        int status,
        String error,
        String message,
        String path
) {
}
