package com.Order.exception;

/**
 * Order / OrderItem ki current state mein requested transition allowed nahi hai
 * (e.g. CONFIRMED order ko cancel karna).
 *
 * IllegalStateException ko hi extend kiya hai, taaki purane jagah jo bhi
 * IllegalStateException pakad raha ho wo pehle ki tarah kaam karta rahe.
 */
public class InvalidOrderStateException extends IllegalStateException {
    public InvalidOrderStateException(String message) {
        super(message);
    }
}
