package com.example.approvalflow.exception;

import com.example.approvalflow.common.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> notFound(ResourceNotFoundException ex, HttpServletRequest request) {
        return response(ex.getMessage(), HttpStatus.NOT_FOUND, request, Map.of());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiErrorResponse> noRoute(NoResourceFoundException ex, HttpServletRequest request) {
        return response("Endpoint not found", HttpStatus.NOT_FOUND, request, Map.of());
    }

    @ExceptionHandler({ForbiddenException.class, AccessDeniedException.class, DisabledException.class})
    public ResponseEntity<ApiErrorResponse> forbidden(Exception ex, HttpServletRequest request) {
        String message = ex instanceof AccessDeniedException
                ? "You do not have permission to perform this action"
                : ex.getMessage();
        return response(message, HttpStatus.FORBIDDEN, request, Map.of());
    }

    @ExceptionHandler({UnauthorizedException.class, AuthenticationException.class})
    public ResponseEntity<ApiErrorResponse> unauthorized(Exception ex, HttpServletRequest request) {
        String message = ex instanceof BadCredentialsException
                ? "Invalid email or password"
                : (ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : "Authentication required");
        return response(message, HttpStatus.UNAUTHORIZED, request, Map.of());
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

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> unreadable(HttpServletRequest request) {
        return response("Malformed JSON or invalid value in request body", HttpStatus.BAD_REQUEST, request, Map.of());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> typeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String message = "Invalid value '" + ex.getValue() + "' for parameter '" + ex.getName() + "'";
        return response(message, HttpStatus.BAD_REQUEST, request, Map.of());
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, IllegalArgumentException.class})
    public ResponseEntity<ApiErrorResponse> badParameter(Exception ex, HttpServletRequest request) {
        return response(ex.getMessage(), HttpStatus.BAD_REQUEST, request, Map.of());
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ApiErrorResponse> duplicate(HttpServletRequest request) {
        return response("Duplicate value violates a unique index", HttpStatus.CONFLICT, request, Map.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> methodNotAllowed(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        return response(ex.getMessage(), HttpStatus.METHOD_NOT_ALLOWED, request, Map.of());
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
