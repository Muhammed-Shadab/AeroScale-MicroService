package com.inventory.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.expression.ExpressionException;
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


@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {


    @ExceptionHandler(ProductIsNotAvailable.class)
    public ResponseEntity<ApiError> handleProductNotAvailable(ProductIsNotAvailable ex, WebRequest request) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), request, ex);
    }

    @ExceptionHandler(OrderGotCancelled.class)
    public ResponseEntity<ApiError> handleOrderCancelled(OrderGotCancelled ex, WebRequest request) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), request, ex);
    }

    @ExceptionHandler(RedisException.class)
    public ResponseEntity<ApiError> handleRedis(RedisException ex, WebRequest request) {
        return build(HttpStatus.SERVICE_UNAVAILABLE,
                "Reservation service is temporarily unavailable. Please try again shortly.", request, ex);
    }

    // Thrown from the reservation flow (e.g. receipt / product not found, reservation already finalised)
    @ExceptionHandler(AmqpRejectAndDontRequeueException.class)
    public ResponseEntity<ApiError> handleRejected(AmqpRejectAndDontRequeueException ex, WebRequest request) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), request, ex);
    }

    // ------------------------------------------------------------------
    // Generic Java exceptions thrown by the service layer
    // ------------------------------------------------------------------

    // Includes NumberFormatException (e.g. UUID.fromString on a malformed orderId)
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException ex, WebRequest request) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), request, ex);
    }

    // Insufficient stock, ledger already exists / not found, reservation in wrong state, ...
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiError> handleIllegalState(IllegalStateException ex, WebRequest request) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), request, ex);
    }

    // ------------------------------------------------------------------
    // Infrastructure exceptions (database / redis / transactions)
    // ------------------------------------------------------------------

    @ExceptionHandler({DataIntegrityViolationException.class, ConcurrencyFailureException.class})
    public ResponseEntity<ApiError> handleDataConflict(DataAccessException ex, WebRequest request) {
        return build(HttpStatus.CONFLICT,
                "The request conflicts with the current state of the data. Please retry.", request, ex);
    }

    // Also covers RedisConnectionFailureException (it extends DataAccessResourceFailureException)
    @ExceptionHandler({DataAccessResourceFailureException.class, TransactionException.class})
    public ResponseEntity<ApiError> handleResourceUnavailable(Exception ex, WebRequest request) {
        return build(HttpStatus.SERVICE_UNAVAILABLE,
                "A required backend service is temporarily unavailable. Please try again shortly.", request, ex);
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiError> handleDataAccess(DataAccessException ex, WebRequest request) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "A data access error occurred while processing the request.", request, ex);
    }

    // ------------------------------------------------------------------
    // Security
    // ------------------------------------------------------------------

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthentication(AuthenticationException ex, WebRequest request) {
        return build(HttpStatus.UNAUTHORIZED, "Authentication is required to access this resource.", request, ex);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex, WebRequest request) {
        return build(HttpStatus.FORBIDDEN, "You do not have permission to access this resource.", request, ex);
    }

    // The only SpEL used in this service is @AuthenticationPrincipal(expression = "id"),
    // which fails when the caller is not authenticated with a valid token.
    @ExceptionHandler(ExpressionException.class)
    public ResponseEntity<ApiError> handleExpression(ExpressionException ex, WebRequest request) {
        return build(HttpStatus.UNAUTHORIZED, "A valid authentication token is required.", request, ex);
    }

    // ------------------------------------------------------------------
    // Safety net
    // ------------------------------------------------------------------

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, WebRequest request) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "Something went wrong on our side. Please try again later.", request, ex);
    }

    // ------------------------------------------------------------------
    // Standard Spring MVC exceptions: keep their status codes, use our body format
    // ------------------------------------------------------------------

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        String message = (body instanceof ProblemDetail pd && pd.getDetail() != null)
                ? pd.getDetail()
                : ex.getMessage();

        ApiError error = new ApiError(
                Instant.now().toString(),
                statusCode.value(),
                reason(statusCode),
                message,
                path(request));

        logIt(statusCode, ex, request);
        return new ResponseEntity<>(error, headers, statusCode);
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private ResponseEntity<ApiError> build(HttpStatus status, String message, WebRequest request, Exception ex) {
        logIt(status, ex, request);
        ApiError body = new ApiError(
                Instant.now().toString(),
                status.value(),
                status.getReasonPhrase(),
                message,
                path(request));
        return ResponseEntity.status(status).body(body);
    }

    private void logIt(HttpStatusCode status, Exception ex, WebRequest request) {
        if (status.is5xxServerError()) {
            log.error("Request {} failed with {}", path(request), status.value(), ex);
        } else {
            log.warn("Request {} rejected with {}: {}", path(request), status.value(), ex.getMessage());
        }
    }

    private static String reason(HttpStatusCode status) {
        HttpStatus resolved = HttpStatus.resolve(status.value());
        return resolved != null ? resolved.getReasonPhrase() : String.valueOf(status.value());
    }

    private static String path(WebRequest request) {
        return request.getDescription(false).replace("uri=", "");
    }
}
