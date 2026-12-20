package com.Order.exception;

import com.Order.controller.OrderController;
import com.Order.entity.ReserveStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * OrderController ke liye central exception handling.
 *
 * NOTE: pehle yaha basePackages = "com.miniProject.AeroScale.order.controller" tha, jo ab exist
 * hi nahi karta (controller com.Order.controller mein hai). Isliye ye handler kabhi chal hi nahi
 * raha tha. basePackageClasses use kiya hai taaki package rename pe dobara ye na toote.
 */
@Slf4j
@RestControllerAdvice(basePackageClasses = OrderController.class)
public class OrderExceptionHandler {

    // ------------------------------------------------------------------
    // Helper
    // ------------------------------------------------------------------
    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    // ==================================================================
    // 1) Business / order exceptions
    // ==================================================================

    @ExceptionHandler(OrderValidationException.class)
    public ProblemDetail handleOrderValidation(OrderValidationException ex) {
        log.warn("Order validation failed: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Order Validation Failed", ex.getMessage());
    }

    @ExceptionHandler(EmptyCartException.class)
    public ProblemDetail handleEmptyCart(EmptyCartException ex) {
        log.warn("Empty cart: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Cart is Empty", ex.getMessage());
    }

    // Order / OrderItem record mila hi nahi (ya buyer ka nahi hai)
    @ExceptionHandler(OrderNotAvailabe.class)
    public ProblemDetail handleOrderNotAvailable(OrderNotAvailabe ex) {
        log.warn("Order not available: {}", ex.getMessage());
        return problem(HttpStatus.NOT_FOUND, "Order Not Found", ex.getMessage());
    }

    // Order ki current state mein ye action allowed nahi (e.g. CONFIRMED ko cancel)
    @ExceptionHandler(InvalidOrderStateException.class)
    public ProblemDetail handleInvalidOrderState(InvalidOrderStateException ex) {
        log.warn("Invalid order state transition: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Invalid Order State", ex.getMessage());
    }

    // Seller wali transition: product is seller ka nahi / available nahi
    @ExceptionHandler(ProductIsNotAvailable.class)
    public ProblemDetail handleProductNotAvailable(ProductIsNotAvailable ex) {
        log.warn("Product not available for this operation: {}", ex.getMessage());
        return problem(HttpStatus.FORBIDDEN, "Product Not Available", ex.getMessage());
    }

    // Vault ke out-of-stock / missing inventory wale IllegalStateException (pehle jaisa hi)
    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleInventoryStateExceptions(IllegalStateException ex) {
        // 409 CONFLICT: flash sale collision
        log.warn("Inventory/state conflict: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Inventory Conflict", ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgumentException(IllegalArgumentException ex) {
        log.warn("Invalid request: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Invalid Request", ex.getMessage());
    }

    // ==================================================================
    // 2) Redis stock reservation
    // ==================================================================

    @ExceptionHandler(RedisException.class)
    public ProblemDetail handleStockReservation(RedisException ex) {
        ReserveStatus status = ex.getStatus();

        if (status == null || status == ReserveStatus.ERROR || status == ReserveStatus.RESERVED) {
            log.error("Stock reservation failed (Redis problem): {}", ex.getMessage(), ex);
            return problem(HttpStatus.SERVICE_UNAVAILABLE, "Stock Reservation Unavailable",
                    "We could not reserve stock right now. Please try again in a moment.");
        }

        log.warn("Stock reservation rejected: {}", status);
        return switch (status) {
            case PRODUCT_NOT_FOUND -> problem(HttpStatus.NOT_FOUND, "Product Not Found",
                    "This product is not available for purchase.");
            case INSUFFICIENT_STOCK -> problem(HttpStatus.CONFLICT, "Out Of Stock",
                    "Not enough stock available for the requested quantity.");
            case ALREADY_RESERVED -> problem(HttpStatus.CONFLICT, "Already Reserved",
                    "Stock is already reserved for this order.");
            case INVALID_QUANTITY -> problem(HttpStatus.BAD_REQUEST, "Invalid Quantity",
                    "The requested quantity is invalid.");
            case EXCEEDS_USER_LIMIT -> problem(HttpStatus.BAD_REQUEST, "Purchase Limit Exceeded",
                    "The requested quantity exceeds the per-user limit for this product.");
            case SALE_NOT_STARTED -> problem(HttpStatus.CONFLICT, "Sale Not Started",
                    "The sale for this product has not started yet.");
            case SALE_ENDED -> problem(HttpStatus.CONFLICT, "Sale Ended",
                    "The sale for this product has ended.");
            default -> problem(HttpStatus.SERVICE_UNAVAILABLE, "Stock Reservation Unavailable",
                    "We could not reserve stock right now. Please try again in a moment.");
        };
    }

    // ==================================================================
    // 3) Database
    // ==================================================================

    // THE FLASH SALE LOCK (concurrency collision)
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLocking(OptimisticLockingFailureException ex) {
        log.warn("Optimistic locking failure: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Checkout Conflict",
                "High traffic alert: The product stock changed while processing your order. Please retry checkout.");
    }

    // Unique constraint (e.g. same idempotencyKey ke 2 parallel requests) / NOT NULL violation
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());
        return problem(HttpStatus.CONFLICT, "Order Conflict",
                "This order conflicts with an existing record (it may have been submitted already). "
                        + "Please check your orders before retrying.");
    }

    // DB / Redis connection down (RedisConnectionFailureException bhi isi ka child hai)
    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class})
    public ProblemDetail handleResourceUnavailable(Exception ex) {
        log.error("Backend resource unavailable (DB/Redis): {}", ex.getMessage(), ex);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Service Temporarily Unavailable",
                "We are having trouble reaching our systems. Please try again shortly.");
    }

    @ExceptionHandler(DataAccessException.class)
    public ProblemDetail handleDataAccess(DataAccessException ex) {
        log.error("Data access error", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Data Access Error",
                "Something went wrong while processing your request. Please try again later.");
    }

    // ==================================================================
    // 4) Other microservices (Product / Payment / Inventory)
    // ==================================================================

    // Connection refused / timeout
    @ExceptionHandler(ResourceAccessException.class)
    public ProblemDetail handleServiceUnreachable(ResourceAccessException ex) {
        log.error("Downstream service unreachable: {}", ex.getMessage(), ex);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Dependent Service Unavailable",
                "A required service is not reachable right now. Please try again shortly.");
    }

    // Downstream ne 4xx / 5xx diya
    @ExceptionHandler(RestClientResponseException.class)
    public ProblemDetail handleDownstreamError(RestClientResponseException ex) {
        int downstreamStatus = ex.getStatusCode().value();
        log.error("Downstream service returned {}: {}", downstreamStatus, ex.getResponseBodyAsString(), ex);
        ProblemDetail problem = problem(HttpStatus.BAD_GATEWAY, "Dependent Service Error",
                "A required service could not complete the request. Please try again later.");
        problem.setProperty("downstreamStatus", downstreamStatus);
        return problem;
    }

    // Baaki RestClient problems (e.g. response parse nahi hua)
    @ExceptionHandler(RestClientException.class)
    public ProblemDetail handleRestClient(RestClientException ex) {
        log.error("Downstream call failed", ex);
        return problem(HttpStatus.BAD_GATEWAY, "Dependent Service Error",
                "A required service returned an unexpected response. Please try again later.");
    }

    // Downstream se 200 mila par data incomplete tha
    @ExceptionHandler(ExternalServiceException.class)
    public ProblemDetail handleExternalService(ExternalServiceException ex) {
        log.error("Downstream returned incomplete data: {}", ex.getMessage(), ex);
        return problem(HttpStatus.BAD_GATEWAY, "Dependent Service Error",
                "A required service returned incomplete data. Please try again later.");
    }

    // ==================================================================
    // 5) Request binding / validation
    // ==================================================================

    // @Valid CheckoutRequest fail
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleBeanValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(fe -> errors.putIfAbsent(fe.getField(), fe.getDefaultMessage()));

        log.warn("Request validation failed: {}", errors);
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Validation Failed",
                "One or more fields are invalid.");
        problem.setProperty("errors", errors);
        return problem;
    }

    // Malformed JSON, galat UUID/enum/date body mein
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadableBody(HttpMessageNotReadableException ex) {
        log.warn("Unreadable request body: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Malformed Request",
                "Request body is missing or malformed.");
    }

    // Path/query param galat type (bad UUID, bad status enum, bad Instant)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        log.warn("Type mismatch for parameter '{}'", ex.getName());
        return problem(HttpStatus.BAD_REQUEST, "Invalid Parameter",
                "Parameter '" + ex.getName() + "' has an invalid value.");
    }

    // ==================================================================
    // 6) Safety net (sabse last mein)
    // ==================================================================

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) throws Exception {

        // @PreAuthorize ka 401/403 Spring Security khud handle karti hai (ExceptionTranslationFilter).
        // Yaha pakadte toh har 403 ek 500 ban jata, isliye as-it-is aage jaane do.
        if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException) {
            throw ex;
        }

        // Spring MVC ke apne exceptions (405, 415, missing param, ...) ka sahi status already
        // unke andar hota hai. Unhe 500 mat bana do, unka status hi use karo.
        if (ex instanceof ErrorResponse errorResponse) {
            ProblemDetail body = errorResponse.getBody();
            body.setProperty("timestamp", Instant.now());
            log.warn("Request rejected: {}", ex.getMessage());
            return ResponseEntity.status(errorResponse.getStatusCode())
                    .headers(errorResponse.getHeaders())
                    .body(body);
        }

        log.error("Unhandled exception in order service", ex);
        ProblemDetail body = problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error",
                "Something went wrong on our side. Please try again later.");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}




//    // Razorpay down ya keys galat
//    @ExceptionHandler(RazorpayException.class)
//    public ProblemDetail handleRazorpay(RazorpayException ex) {
//        log.error("Razorpay call failed", ex);
//        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
//                "Payment gateway is unavailable, please try again");
//        problem.setTitle("Payment Gateway Error");
//        problem.setProperty("timestamp", Instant.now());
//        return problem;
//    }
