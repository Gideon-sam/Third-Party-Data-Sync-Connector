package com.growfin.datasync.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Turns every exception from a controller into the same JSON error. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** A @Valid request body has wrong fields. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleInvalidFields(MethodArgumentNotValidException e) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : e.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        return reply(HttpStatus.BAD_REQUEST, "Please check the form", fieldErrors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException e) {
        return reply(HttpStatus.BAD_REQUEST, "The request body is missing or not valid", Map.of());
    }

    /** For example /api/connections/abc, where a number is needed. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleWrongType(MethodArgumentTypeMismatchException e) {
        return reply(HttpStatus.BAD_REQUEST, "Please check the request", Map.of(e.getName(), "is not valid"));
    }

    @ExceptionHandler(InvalidMappingException.class)
    public ResponseEntity<ErrorResponse> handleInvalidMapping(InvalidMappingException e) {
        return reply(HttpStatus.BAD_REQUEST, e.getMessage(), Map.of());
    }

    @ExceptionHandler({ConnectionNotFoundException.class, RunNotFoundException.class})
    public ResponseEntity<ErrorResponse> handleNotFound(RuntimeException e) {
        return reply(HttpStatus.NOT_FOUND, e.getMessage(), Map.of());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleUnknownUrl(NoResourceFoundException e) {
        return reply(HttpStatus.NOT_FOUND, "This URL does not exist", Map.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleWrongMethod(HttpRequestMethodNotSupportedException e) {
        return reply(HttpStatus.METHOD_NOT_ALLOWED, e.getMethod() + " is not allowed for this URL", Map.of());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleWrongMediaType(HttpMediaTypeNotSupportedException e) {
        return reply(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Please send JSON", Map.of());
    }

    @ExceptionHandler(SyncAlreadyRunningException.class)
    public ResponseEntity<ErrorResponse> handleConflict(SyncAlreadyRunningException e) {
        return reply(HttpStatus.CONFLICT, e.getMessage(), Map.of());
    }

    /** Anything we did not expect. The details go to our log, never to the user. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
        log.error("Unexpected error", e);
        return ResponseEntity.internalServerError()
                .body(new ErrorResponse(500, "Something went wrong, try again", Map.of()));
    }

    private static ResponseEntity<ErrorResponse> reply(
            HttpStatus status, String message, Map<String, String> fieldErrors) {
        log.warn("Request refused: {} {} {}", status.value(), message, fieldErrors);
        return ResponseEntity.status(status).body(new ErrorResponse(status.value(), message, fieldErrors));
    }
}
