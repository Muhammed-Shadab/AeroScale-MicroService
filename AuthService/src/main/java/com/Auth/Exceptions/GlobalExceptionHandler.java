package com.Auth.Exceptions;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.NoSuchElementException;

/**
 * Handles the exceptions that none of the module specific handlers
 * (Auth / Buyer / Seller / Client) deal with. Only translates exceptions into HTTP responses,
 * no business logic here. Response bodies are plain text, same as the existing handlers.
 *
 * Ordering: module handlers (@Order(1)) run first, then this one, and the catch-all
 * handler in ClientExceptionHandler runs last.
 *
 * Extends ResponseEntityExceptionHandler so standard Spring MVC errors (bad JSON, bad path
 * variable / UUID, missing request param, wrong HTTP method, unknown URL, ...) return the
 * proper 4xx status instead of falling into the catch-all 500.
 */
@Slf4j
@Order(2)
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    // ---------------- generic java exceptions ----------------

    // e.g. "Admin accounts cannot be self-registered"
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("Bad request: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ex.getMessage());
    }

    // e.g. Optional.get() on a record that does not exist
    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<String> handleNoSuchElement(NoSuchElementException ex) {
        log.warn("Requested record not found: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Requested record was not found");
    }

    // ---------------- database ----------------

    // e.g. duplicate email / phone registered at the same moment (unique constraint)
    @ExceptionHandler({DataIntegrityViolationException.class, ConcurrencyFailureException.class})
    public ResponseEntity<String> handleDataConflict(Exception ex) {
        log.warn("Data conflict: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body("Request conflicts with existing data. Please check your input and try again");
    }

    // database / redis down, cannot open a transaction
    @ExceptionHandler({DataAccessResourceFailureException.class, TransactionException.class})
    public ResponseEntity<String> handleResourceUnavailable(Exception ex) {
        log.error("Backend resource unavailable", ex);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body("Service is temporarily unavailable. Please try again shortly");
    }

    // ---------------- security (thrown from inside controllers / @PreAuthorize) ----------------

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<String> handleAuthentication(AuthenticationException ex) {
        log.warn("Authentication failed: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Authentication is required to access this resource");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<String> handleAccessDenied(AccessDeniedException ex) {
        log.warn("Access denied: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body("You do not have permission to access this resource");
    }

    // ---------------- standard Spring MVC exceptions ----------------

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        String message = (body instanceof ProblemDetail pd && pd.getDetail() != null)
                ? pd.getDetail()
                : ex.getMessage();

        if (statusCode.is5xxServerError()) {
            log.error("Request failed with {}", statusCode.value(), ex);
        } else {
            log.warn("Request rejected with {}: {}", statusCode.value(), ex.getMessage());
        }
        return new ResponseEntity<Object>(message, headers, statusCode);
    }
}
