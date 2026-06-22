package com.halcyon.platform.dsl.model;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;

public enum LogicalOperator {

    AND,
    OR,
    NOT;

    public static LogicalOperator parse(String value) {
        try {
            return valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Unknown logical operator: '%s'. Allowed: AND, OR, NOT"
                            .formatted(value));
        }
    }
}
