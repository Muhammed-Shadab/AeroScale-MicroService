package com.product.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class ProductExceptionHandler {

    @ExceptionHandler(ProductNotFoundException.class)
    public ProblemDetail handleProductNotFound(
            ProductNotFoundException ex,
            HttpServletRequest request) {
        return build(
                HttpStatus.NOT_FOUND,
                "Product Not Found",
                ex.getMessage(),
                "PRODUCT_NOT_FOUND",
                request
        );
    }

    @ExceptionHandler(ProductUnavailableException.class)
    public ProblemDetail handleProductUnavailable(
            ProductUnavailableException ex,
            HttpServletRequest request) {
        return build(
                HttpStatus.CONFLICT,
                "Product Unavailable",
                ex.getMessage(),
                "PRODUCT_UNAVAILABLE",
                request
        );
    }

    @ExceptionHandler(InventoryServiceException.class)
    public ProblemDetail handleInventoryServiceFailure(
            InventoryServiceException ex,
            HttpServletRequest request) {
        log.error("Inventory Service request failed", ex);
        return build(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Inventory Service Unavailable",
                "Inventory service is temporarily unavailable. Please try again later.",
                "INVENTORY_SERVICE_UNAVAILABLE",
                request
        );
    }

    @ExceptionHandler(ImageUploadException.class)
    public ProblemDetail handleImageUploadFailure(
            ImageUploadException ex,
            HttpServletRequest request) {
        log.error("Product image upload failed", ex);
        return build(
                HttpStatus.BAD_GATEWAY,
                "Image Upload Failed",
                "The image could not be uploaded right now. Please try again later.",
                "IMAGE_UPLOAD_FAILED",
                request
        );
    }

    @ExceptionHandler(ImageTooLargeException.class)
    public ProblemDetail handleImageTooLarge(
            ImageTooLargeException ex,
            HttpServletRequest request) {
        return build(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "Image Too Large",
                ex.getMessage(),
                "IMAGE_TOO_LARGE",
                request
        );
    }

    // MethodArgumentNotValidException is a BindException, so this also handles
    // @Valid request DTO failures from JSON and multipart @RequestPart payloads.
    @ExceptionHandler(BindException.class)
    public ProblemDetail handleValidationFailure(
            BindException ex,
            HttpServletRequest request) {
        ProblemDetail problem = build(
                HttpStatus.BAD_REQUEST,
                "Validation Failed",
                "One or more request fields are invalid.",
                "VALIDATION_FAILED",
                request
        );

        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(
            ConstraintViolationException ex,
            HttpServletRequest request) {
        ProblemDetail problem = build(
                HttpStatus.BAD_REQUEST,
                "Validation Failed",
                "One or more request values are invalid.",
                "VALIDATION_FAILED",
                request
        );

        Map<String, String> errors = new LinkedHashMap<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            errors.putIfAbsent(violation.getPropertyPath().toString(), violation.getMessage());
        }
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleMalformedRequest(
            HttpMessageNotReadableException ex,
            HttpServletRequest request) {
        return build(
                HttpStatus.BAD_REQUEST,
                "Malformed Request",
                "The request body is malformed or contains an invalid value.",
                "MALFORMED_REQUEST",
                request
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request) {
        return build(
                HttpStatus.BAD_REQUEST,
                "Invalid Parameter",
                "Parameter '" + ex.getName() + "' has an invalid format.",
                "INVALID_PARAMETER",
                request
        );
    }

    @ExceptionHandler({
            MissingServletRequestPartException.class,
            MissingServletRequestParameterException.class
    })
    public ProblemDetail handleMissingRequestPart(
            Exception ex,
            HttpServletRequest request) {
        return build(
                HttpStatus.BAD_REQUEST,
                "Missing Request Data",
                "A required request part or parameter is missing.",
                "MISSING_REQUEST_DATA",
                request
        );
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleContainerUploadLimit(
            MaxUploadSizeExceededException ex,
            HttpServletRequest request) {
        return build(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "Upload Too Large",
                "The uploaded file exceeds the maximum allowed size.",
                "UPLOAD_TOO_LARGE",
                request
        );
    }

    @ExceptionHandler(MultipartException.class)
    public ProblemDetail handleMultipartFailure(
            MultipartException ex,
            HttpServletRequest request) {
        return build(
                HttpStatus.BAD_REQUEST,
                "Invalid Multipart Request",
                "The multipart request could not be processed.",
                "INVALID_MULTIPART_REQUEST",
                request
        );
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ProblemDetail handleUnsupportedMediaType(
            HttpMediaTypeNotSupportedException ex,
            HttpServletRequest request) {
        return build(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Unsupported Media Type",
                "The request Content-Type is not supported by this endpoint.",
                "UNSUPPORTED_MEDIA_TYPE",
                request
        );
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ProblemDetail handleMethodNotAllowed(
            HttpRequestMethodNotSupportedException ex,
            HttpServletRequest request) {
        return build(
                HttpStatus.METHOD_NOT_ALLOWED,
                "Method Not Allowed",
                "The HTTP method is not supported for this endpoint.",
                "METHOD_NOT_ALLOWED",
                request
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(
            DataIntegrityViolationException ex,
            HttpServletRequest request) {
        log.warn("Database integrity constraint was violated", ex);
        return build(
                HttpStatus.CONFLICT,
                "Data Conflict",
                "The operation conflicts with the current data constraints.",
                "DATA_INTEGRITY_VIOLATION",
                request
        );
    }

    @ExceptionHandler({
            DataAccessResourceFailureException.class,
            RedisSystemException.class,
            RestClientException.class
    })
    public ProblemDetail handleDependencyFailure(
            Exception ex,
            HttpServletRequest request) {
        log.error("A Product Service dependency is unavailable", ex);
        return build(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Dependency Unavailable",
                "A required service or data store is temporarily unavailable. Please try again later.",
                "DEPENDENCY_UNAVAILABLE",
                request
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(
            IllegalArgumentException ex,
            HttpServletRequest request) {
        return build(
                HttpStatus.BAD_REQUEST,
                "Invalid Request",
                ex.getMessage() == null ? "The request contains an invalid value." : ex.getMessage(),
                "INVALID_REQUEST",
                request
        );
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpectedFailure(
            Exception ex,
            HttpServletRequest request) {
        log.error("Unhandled exception in Product Service for path {}", request.getRequestURI(), ex);
        return build(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Internal Server Error",
                "An unexpected error occurred. Please try again later.",
                "INTERNAL_SERVER_ERROR",
                request
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail handleResponseStatusException(
            ResponseStatusException ex,
            HttpServletRequest request) {

        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());

        return build(
                status,
                status.getReasonPhrase(),
                ex.getReason() != null ? ex.getReason() : "Request could not be processed.",
                "REQUEST_REJECTED",
                request
        );
    }

    private ProblemDetail build(
            HttpStatus status,
            String title,
            String detail,
            String code,
            HttpServletRequest request) {

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setInstance(java.net.URI.create(request.getRequestURI()));
        problem.setProperty("code", code);
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
