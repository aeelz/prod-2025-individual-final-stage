package com.halcyon.platform.common.infrastructure.web.exception.handler;

import com.halcyon.platform.common.infrastructure.web.dto.ErrorResponse;
import com.halcyon.platform.common.infrastructure.web.exception.AppException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(AppException.class)
    public ResponseEntity<ErrorResponse> handleAppException(AppException ex, HttpServletRequest request) {
        ErrorCode errorCode = ex.getErrorCode();
        HttpStatus status = errorCode.getHttpStatus();

        if (status.is5xxServerError()) {
            log.error("[{}] {} — {}", errorCode.getCode(), request.getRequestURI(), ex.getMessage(), ex);
        } else {
            log.warn("[{}] {} — {}", errorCode.getCode(), request.getRequestURI(), ex.getMessage());
        }

        return ResponseEntity
                .status(status)
                .body(ErrorResponse.of(
                        errorCode.getCode(),
                        ex.getMessage(),
                        status.value(),
                        request.getRequestURI()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
                                                          MethodArgumentNotValidException ex,
                                                          HttpServletRequest request) {
        List<ErrorResponse.FieldViolation> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> new ErrorResponse.FieldViolation(
                        fieldError.getField(),
                        fieldError.getRejectedValue(),
                        fieldError.getDefaultMessage()))
                .toList();

        log.warn("Validation failed: [{}]: {} violation(s)", request.getRequestURI(), violations);

        return ResponseEntity
                .status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(ErrorResponse.ofValidation(request.getRequestURI(), violations));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(
                                                                   ConstraintViolationException ex,
                                                                   HttpServletRequest request) {
        List<ErrorResponse.FieldViolation> violations = ex.getConstraintViolations().stream()
                .map(cv -> new ErrorResponse.FieldViolation(
                        extractFieldName(cv.getPropertyPath().toString()),
                        cv.getInvalidValue(),
                        cv.getMessage()))
                .toList();

        log.warn("Constraint violation failed [{}]: {} violation(s)", request.getRequestURI(), violations.size());

        return ResponseEntity
                .status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(ErrorResponse.ofValidation(request.getRequestURI(), violations));
    }

    private String extractFieldName(String propertyPath) {
        String[] parts = propertyPath.split("\\.");
        return parts[parts.length - 1];
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(
                                                              AuthenticationException ex,
                                                              HttpServletRequest request) {
        log.warn("Authentication required [{}]: {}", request.getRequestURI(), ex.getMessage());

        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(ErrorResponse.of(
                        ErrorCode.TOKEN_INVALID.getCode(),
                        "Authentication required",
                        HttpStatus.UNAUTHORIZED.value(),
                        request.getRequestURI()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(
                                                            AccessDeniedException ex,
                                                            HttpServletRequest request) {
        log.warn("Access denied [{}]: {}", request.getRequestURI(), ex.getMessage());

        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(ErrorResponse.of(
                        ErrorCode.ACCESS_DENIED.getCode(),
                        ErrorCode.ACCESS_DENIED.getDefaultMessage(),
                        HttpStatus.FORBIDDEN.value(),
                        request.getRequestURI()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleNotReadable(
                                                           HttpMessageNotReadableException ex,
                                                           HttpServletRequest request) {
        log.warn("Malformed request body [{}]: {}", request.getRequestURI(), ex.getMessage());

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(
                        "REQ_001",
                        "Malformed or missing request body",
                        HttpStatus.BAD_REQUEST.value(),
                        request.getRequestURI()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(
                                                            MethodArgumentTypeMismatchException ex,
                                                            HttpServletRequest request) {
        String expectedType = ex.getRequiredType() != null
                ? ex.getRequiredType().getSimpleName()
                : "unknown";

        String message = "Parameter '%s' must be of type %s, got: '%s'"
                .formatted(ex.getName(), expectedType, ex.getValue());

        log.warn("Type mismatch [{}]: {}", request.getRequestURI(), message);

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(
                        "REQ_002",
                        message,
                        HttpStatus.BAD_REQUEST.value(),
                        request.getRequestURI()));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(
                                                            MissingServletRequestParameterException ex,
                                                            HttpServletRequest request) {
        String message = "Required query parameter '%s' of type '%s' is missing"
                .formatted(ex.getParameterName(), ex.getParameterType());

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(
                        "REQ_003",
                        message,
                        HttpStatus.BAD_REQUEST.value(),
                        request.getRequestURI()));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(
                                                                  HttpRequestMethodNotSupportedException ex,
                                                                  HttpServletRequest request) {
        String message = "Method '%s' is not supported. Allowed: %s"
                .formatted(ex.getMethod(), ex.getSupportedHttpMethods());

        return ResponseEntity
                .status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(ErrorResponse.of(
                        "REQ_004",
                        message,
                        HttpStatus.METHOD_NOT_ALLOWED.value(),
                        request.getRequestURI()));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleUnsupportedMediaType(
                                                                    HttpMediaTypeNotSupportedException ex,
                                                                    HttpServletRequest request) {
        String message = "Content-Type '%s' is not supported. Use application/json"
                .formatted(ex.getContentType());

        return ResponseEntity
                .status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(ErrorResponse.of(
                        "REQ_005",
                        message,
                        HttpStatus.UNSUPPORTED_MEDIA_TYPE.value(),
                        request.getRequestURI()));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResource(
                                                          NoResourceFoundException ex,
                                                          HttpServletRequest request) {
        String message = "Endpoint not found: %s %s"
                .formatted(request.getMethod(), request.getRequestURI());

        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(
                        "REQ_006",
                        message,
                        HttpStatus.NOT_FOUND.value(),
                        request.getRequestURI()));
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(
                                                                      org.springframework.dao.DataIntegrityViolationException ex,
                                                                      HttpServletRequest request) {
        log.warn("Data integrity violation [{}]: {}", request.getRequestURI(), ex.getMessage());

        String message = "Database integrity violation";
        String code = "DATA_ERROR";

        if (ex.getMessage() != null && ex.getMessage().contains("invalid input syntax for type json")) {
            message = "Invalid JSON syntax in request properties or configuration";
            code = "REQ_007";
        }

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(
                        code,
                        message,
                        HttpStatus.BAD_REQUEST.value(),
                        request.getRequestURI()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(
                                                          Exception ex,
                                                          HttpServletRequest request) {
        log.error("Unexpected error [{}]: {}", request.getRequestURI(), ex.getMessage(), ex);

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of(
                        ErrorCode.INTERNAL_ERROR.getCode(),
                        ErrorCode.INTERNAL_ERROR.getDefaultMessage(),
                        HttpStatus.INTERNAL_SERVER_ERROR.value(),
                        request.getRequestURI()));
    }
}
