package com.Order.exception;

/**
 * Dusri service (Product / Payment / Inventory) se response mila, par wo
 * incomplete ya unexpected hai (null body, missing entry, etc.).
 * HTTP mein ye 502 Bad Gateway banta hai.
 */
public class ExternalServiceException extends RuntimeException {
    public ExternalServiceException(String message) {
        super(message);
    }

    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
