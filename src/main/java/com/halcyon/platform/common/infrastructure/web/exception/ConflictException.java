package com.halcyon.platform.common.infrastructure.web.exception;

public class ConflictException extends AppException {

    public ConflictException(ErrorCode errorCode) {
        super(errorCode);
    }

    public ConflictException(ErrorCode errorCode, String detail) {
        super(errorCode, errorCode.getDefaultMessage() + ": " + detail);
    }
}
