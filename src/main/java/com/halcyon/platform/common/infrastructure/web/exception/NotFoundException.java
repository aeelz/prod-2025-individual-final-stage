package com.halcyon.platform.common.infrastructure.web.exception;

public class NotFoundException extends AppException {

    public NotFoundException(ErrorCode errorCode) {
        super(errorCode);
    }

    public NotFoundException(ErrorCode errorCode, String id) {
        super(errorCode, errorCode.getDefaultMessage() + ": " + id);
    }
}
