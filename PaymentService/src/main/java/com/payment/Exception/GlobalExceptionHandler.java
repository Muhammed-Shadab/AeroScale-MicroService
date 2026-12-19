package com.payment.Exception;

import com.razorpay.RazorpayException;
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

import java.time.Instant;

/**
 * Handles every exception that PaymentExceptionHandler does not deal with.
 * Only translates exceptions into HTTP responses, no business logic here.
 * Uses the same ProblemDetail format (title + detail + timestamp) as PaymentExceptionHandler.
 *
 * Ordering: PaymentExceptionHandler (@Order(1)) gets the first chance, this one runs after it.
 *
 * Extends ResponseEntityExceptionHandler so standard Spring MVC errors (bad JSON, bad UUID in the
 * URL, wrong HTTP method, unknown URL, ...) and ResponseStatusException (the 403 thrown in
 * updatePaymentStatus) keep their proper status instead of falling into the catch-all 500.
 */
@Slf4j
@Order(2)
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    // ---------------- payment gateway ----------------

    // Razorpay rejected / failed the call (network, bad credentials, invalid request, ...)
    @ExceptionHandler(RazorpayException.class)
    public ProblemDetail handleRazorpay(RazorpayException ex) {
        log.error("Razorpay call failed", ex);
        return problem(HttpStatus.BAD_GATEWAY, "Payment Gateway Error",
                "The payment gateway could not process the request. Please try again shortly");
    }

    // amount does not fit into the paise value sent to Razorpay (intValueExact)
    @ExceptionHandler(ArithmeticException.class)
    public ProblemDetail handleArithmetic(ArithmeticException ex) {
        log.warn("Invalid payment amount: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Bad Request", "Payment amount is invalid or out of the supported range");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("Bad request: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
    }

    // ---------------- database ----------------

    // e.g. two requests creating the same order / same paymentId at the same time (unique constraints)
    @ExceptionHandler({DataIntegrityViolationException.class, ConcurrencyFailureException.class})
    public ProblemDetail handleDataConflict(Exception ex) {
        log.warn("Data conflict: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Conflict",
                "Request conflicts with existing data. Please check your input and try again");
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, TransactionException.class})
    public ProblemDetail handleResourceUnavailable(Exception ex) {
        log.error("Database unavailable", ex);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Service Unavailable",
                "Service is temporarily unavailable. Please try again shortly");
    }

    // ---------------- security ----------------

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthentication(AuthenticationException ex) {
        log.warn("Authentication failed: {}", ex.getMessage());
        return problem(HttpStatus.UNAUTHORIZED, "Unauthorized", "Authentication is required to access this resource");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        log.warn("Access denied: {}", ex.getMessage());
        return problem(HttpStatus.FORBIDDEN, "Forbidden", "You do not have permission to access this resource");
    }

    // ---------------- safety net ----------------

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unexpected error in PaymentService", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error",
                "Something went wrong on our side. Please try again later");
    }

    // ---------------- standard Spring MVC exceptions: keep status, add timestamp, log ----------------

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        if (statusCode.is5xxServerError()) {
            log.error("Request failed with {}", statusCode.value(), ex);
        } else {
            log.warn("Request rejected with {}: {}", statusCode.value(), ex.getMessage());
        }

        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        if (response != null && response.getBody() instanceof ProblemDetail pd) {
            pd.setProperty("timestamp", Instant.now());
        }
        return response;
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detail);
        p.setTitle(title);
        p.setProperty("timestamp", Instant.now());
        return p;
    }
}