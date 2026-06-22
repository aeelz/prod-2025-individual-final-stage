package com.halcyon.platform.common.infrastructure.web.exception;

public class ForbiddenException extends AppException {

    public ForbiddenException(ErrorCode errorCode) {
        super(errorCode);
    }

    public ForbiddenException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
