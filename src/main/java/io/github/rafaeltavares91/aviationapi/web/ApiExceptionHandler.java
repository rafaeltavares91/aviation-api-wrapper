package io.github.rafaeltavares91.aviationapi.web;

import io.github.rafaeltavares91.aviationapi.exception.AirportNotFoundException;
import io.github.rafaeltavares91.aviationapi.exception.AirportUnavailableException;
import io.github.rafaeltavares91.aviationapi.exception.InvalidIcaoCodeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(AirportRateLimiter.RateLimitExceededException.class)
    ResponseEntity<ApiError> rateLimited(AirportRateLimiter.RateLimitExceededException exception) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(exception.retryAfterSeconds))
                .body(new ApiError("RATE_LIMIT_EXCEEDED", exception.getMessage()));
    }

    @ExceptionHandler(InvalidIcaoCodeException.class)
    ResponseEntity<ApiError> invalidIcao(InvalidIcaoCodeException exception) {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_ICAO", exception.getMessage()));
    }

    @ExceptionHandler(AirportNotFoundException.class)
    ResponseEntity<ApiError> notFound(AirportNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("AIRPORT_NOT_FOUND", exception.getMessage()));
    }

    @ExceptionHandler(AirportUnavailableException.class)
    ResponseEntity<ApiError> unavailable(AirportUnavailableException exception) {
        log.warn("Airport lookup unavailable: {}", exception.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ApiError("AIRPORT_DATA_UNAVAILABLE", exception.getMessage()));
    }

    public record ApiError(String code, String message) {}
}
