package com.halcyon.platform.common.infrastructure.web.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Exception hierarchy")
class ExceptionHierarchyTest {

    @Test
    @DisplayName("AppException with default message")
    void appExceptionDefaultMessage() {
        AppException ex = new AppException(ErrorCode.EXPERIMENT_NOT_FOUND);
        assertThat(ex.getMessage()).isEqualTo("Experiment not found");
        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.EXPERIMENT_NOT_FOUND);
    }

    @Test
    @DisplayName("AppException with custom message")
    void appExceptionCustomMessage() {
        AppException ex = new AppException(ErrorCode.EXPERIMENT_NOT_FOUND, "exp-123 not found");
        assertThat(ex.getMessage()).isEqualTo("exp-123 not found");
    }

    @Test
    @DisplayName("AppException with cause")
    void appExceptionWithCause() {
        RuntimeException cause = new RuntimeException("root cause");
        AppException ex = new AppException(ErrorCode.INTERNAL_ERROR, "failed", cause);
        assertThat(ex.getCause()).isEqualTo(cause);
    }

    @Test
    @DisplayName("BusinessException extends AppException")
    void businessException() {
        BusinessException ex = new BusinessException(ErrorCode.INVALID_FLAG_VALUE_TYPE, "bad type");
        assertThat(ex).isInstanceOf(AppException.class);
        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INVALID_FLAG_VALUE_TYPE);
    }

    @Test
    @DisplayName("NotFoundException extends AppException")
    void notFoundException() {
        NotFoundException ex = new NotFoundException(ErrorCode.FLAG_NOT_FOUND, "btn_color");
        assertThat(ex).isInstanceOf(AppException.class);
    }

    @Test
    @DisplayName("ConflictException extends AppException")
    void conflictException() {
        ConflictException ex = new ConflictException(ErrorCode.FLAG_KEY_ALREADY_CREATED, "btn_color");
        assertThat(ex).isInstanceOf(AppException.class);
    }

    @Test
    @DisplayName("ForbiddenException with default message")
    void forbiddenExceptionDefault() {
        ForbiddenException ex = new ForbiddenException(ErrorCode.ACCESS_DENIED);
        assertThat(ex.getMessage()).isEqualTo("Access denied");
    }

    @Test
    @DisplayName("ForbiddenException with custom message")
    void forbiddenExceptionCustom() {
        ForbiddenException ex = new ForbiddenException(ErrorCode.ACCESS_DENIED, "custom");
        assertThat(ex.getMessage()).isEqualTo("custom");
    }

    @Test
    @DisplayName("AuthException with default message")
    void authExceptionDefault() {
        AuthException ex = new AuthException(ErrorCode.TOKEN_INVALID);
        assertThat(ex.getMessage()).isEqualTo("Token is invalid");
    }

    @Test
    @DisplayName("AuthException with custom message")
    void authExceptionCustom() {
        AuthException ex = new AuthException(ErrorCode.TOKEN_EXPIRED, "jwt expired at ...");
        assertThat(ex.getMessage()).isEqualTo("jwt expired at ...");
    }

    @Test
    @DisplayName("ErrorCode covers all HTTP statuses")
    void errorCodeStatuses() {
        for (ErrorCode code : ErrorCode.values()) {
            assertThat(code.getCode()).isNotBlank();
            assertThat(code.getDefaultMessage()).isNotBlank();
            assertThat(code.getHttpStatus()).isNotNull();
        }
    }
}
