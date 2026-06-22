package com.halcyon.platform.dsl.model;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import java.util.Map;

public enum ComparisonOperator {

    EQUALS("=="),
    NOT_EQUALS("!="),
    IN("IN"),
    NOT_IN("NOT_IN"),
    GREATER_THAN(">"),
    GREATER_THAN_OR_EQUAL(">="),
    LESS_THAN("<"),
    LESS_THAN_OR_EQUAL("<=");

    private final String symbol;

    ComparisonOperator(String symbol) {
        this.symbol = symbol;
    }

    public String symbol() {
        return this.symbol;
    }

    private static final Map<String, ComparisonOperator> BY_SYMBOL = Map.of(
            "==", EQUALS,
            "!=", NOT_EQUALS,
            "IN", IN,
            "NOT_IN", NOT_IN,
            "NOT IN", NOT_IN,
            ">", GREATER_THAN,
            ">=", GREATER_THAN_OR_EQUAL,
            "<", LESS_THAN,
            "<=", LESS_THAN_OR_EQUAL);

    public static ComparisonOperator parse(String value) {
        String normalized = value.trim().toUpperCase();
        ComparisonOperator op = BY_SYMBOL.get(normalized);

        if (op == null) {
            op = BY_SYMBOL.get(value.trim());
        }

        if (op == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Unknown comparison operator: '%s'. Allowed: ==, !=, IN, NOT_IN, >, >=, <, <="
                            .formatted(value));
        }

        return op;
    }

    public boolean isCollectionOperator() {
        return this == IN || this == NOT_IN;
    }

    public boolean isOrderingOperator() {
        return this == GREATER_THAN || this == LESS_THAN || this == LESS_THAN_OR_EQUAL || this == GREATER_THAN_OR_EQUAL;
    }
}
