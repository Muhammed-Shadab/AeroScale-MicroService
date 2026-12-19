package com.Auth.Exceptions.ClientExceptions;


import com.Auth.Exceptions.AuthException.UserAlreadyExistsException;
import lombok.extern.slf4j.Slf4j;
import org.apache.coyote.Response;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

// Lowest priority on purpose: this advice holds the catch-all Exception handler,
// so every more specific advice must get its chance first.
@Slf4j
@Order(Ordered.LOWEST_PRECEDENCE)
@RestControllerAdvice
public class ClientExceptionHandler {

    @ExceptionHandler(HttpClientErrorException.class)
    public ResponseEntity<?> userAlreadyExistsExceptionHandler(HttpClientErrorException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body("Error Happend With RestClient");
    }

    // Other service answered with a 5xx
    @ExceptionHandler(HttpServerErrorException.class)
    public ResponseEntity<?> downstreamServerErrorHandler(HttpServerErrorException ex) {
        log.error("Dependent service returned {}", ex.getStatusCode(), ex);
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body("A dependent service failed to process the request");
    }

    // Other service is down / connection refused / timed out
    @ExceptionHandler(ResourceAccessException.class)
    public ResponseEntity<?> downstreamUnreachableHandler(ResourceAccessException ex) {
        log.error("Dependent service is unreachable", ex);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("A dependent service is currently unreachable. Please try again shortly");
    }

    // Any other RestClient failure (e.g. unreadable response body)
    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<?> restClientExceptionHandler(RestClientException ex) {
        log.error("Failed to communicate with a dependent service", ex);
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body("Failed to communicate with a dependent service");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> runtimeExceptionHandler(Exception ex) {
        log.error("Unexpected error in UserService", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Some thing unexpected happen in UserService");
    }
}
