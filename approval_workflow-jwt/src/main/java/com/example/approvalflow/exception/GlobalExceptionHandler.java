package com.example.approvalflow.exception;

import com.example.approvalflow.common.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> notFound(ResourceNotFoundException ex, HttpServletRequest request) {
        return response(ex.getMessage(), HttpStatus.NOT_FOUND, request, Map.of());
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ApiErrorResponse> badRequest(BadRequestException ex, HttpServletRequest request) {
        return response(ex.getMessage(), HttpStatus.BAD_REQUEST, request, Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> validation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(error ->
                errors.put(error.getField(), error.getDefaultMessage()));
        return response("Validation failed", HttpStatus.BAD_REQUEST, request, errors);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, DuplicateKeyException.class})
    public ResponseEntity<ApiErrorResponse> invalidRequest(Exception ex, HttpServletRequest request) {
        return response("Invalid request", HttpStatus.BAD_REQUEST, request, Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> unexpected(HttpServletRequest request) {
        return response("An unexpected error occurred", HttpStatus.INTERNAL_SERVER_ERROR, request, Map.of());
    }

    private ResponseEntity<ApiErrorResponse> response(
            String message, HttpStatus status, HttpServletRequest request, Map<String, String> fieldErrors) {
        ApiErrorResponse body = new ApiErrorResponse(
                false, message, status.value(), request.getRequestURI(), Instant.now(), fieldErrors);
        return ResponseEntity.status(status).body(body);
    }
}
