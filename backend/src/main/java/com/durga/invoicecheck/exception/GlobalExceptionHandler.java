package com.durga.invoicecheck.exception;

import com.durga.invoicecheck.dto.Dtos.ApiError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.List;

// One place for errors so the frontend always gets the same JSON shape:
// { status, error, details[], at }. No stack traces leaking to the page.
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // bean validation failed, e.g. amount missing or email looks wrong
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
        List<String> details = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .toList();
        log.warn("bad check request: {}", details);
        return ResponseEntity.badRequest()
                .body(new ApiError(400, "Validation failed", details, Instant.now()));
    }

    // body is not valid JSON / a date or number could not be parsed
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException ex) {
        log.warn("unreadable request body: {}", ex.getMostSpecificCause().getMessage());
        return ResponseEntity.badRequest().body(new ApiError(
                400, "Could not read request body",
                List.of("Check the JSON fields, dates should be yyyy-MM-dd"),
                Instant.now()));
    }

    // anything else - log it properly, tell the caller very little
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleAnythingElse(Exception ex) {
        log.error("unexpected error", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiError(
                500, "Something went wrong on the server",
                List.of(), Instant.now()));
    }
}
