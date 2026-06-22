package com.halcyon.platform.dsl.model;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;

public record ComparisonNode(

                             String attribute,
                             ComparisonOperator operator,
                             Object value)
        implements TargetingNode {

    public ComparisonNode {
        if (attribute == null || attribute.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_DSL_SYNTAX, "Comparison attribute must not be blank");
        }

        if (operator == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Comparison operator must not be null for attribute: " + attribute);
        }

        if (value == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Comparison value must not be null for attribute: " + attribute);
        }
    }
}
