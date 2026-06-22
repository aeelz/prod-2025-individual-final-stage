package com.halcyon.platform.dsl.model;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import java.util.List;

public record LogicalNode(
                          LogicalOperator operator,
                          List<TargetingNode> conditions)
        implements TargetingNode {

    public LogicalNode {
        if (operator == null) {
            throw new BusinessException(ErrorCode.INVALID_DSL_SYNTAX, "Logical operator must not be null");
        }
        if (conditions == null || conditions.isEmpty()) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Logical node '%s' must have at least one condition");
        }

        if (operator == LogicalOperator.NOT && conditions.size() != 1) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "NOT operator must have exactly one condition, got: " + conditions.size());
        }

        conditions = List.copyOf(conditions);
    }
}
