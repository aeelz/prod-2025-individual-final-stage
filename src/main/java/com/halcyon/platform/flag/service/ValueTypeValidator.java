package com.halcyon.platform.flag.service;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class ValueTypeValidator {

    public String validateAndSerialize(Object rawValue, FeatureFlag.ValueType valueType) {
        return switch (valueType) {
            case STRING -> validateString(rawValue);
            case NUMBER -> validateNumber(rawValue);
            case BOOLEAN -> validateBoolean(rawValue);
        };
    }

    private String validateString(Object value) {
        if (!(value instanceof String)) {
            throw new BusinessException(
                    ErrorCode.INVALID_FLAG_VALUE_TYPE,
                    "Value type STRING expects a string, but got: %s (%s)"
                            .formatted(value, value.getClass().getSimpleName()));
        }

        return (String) value;
    }

    private String validateNumber(Object value) {
        if (value instanceof Number number) {
            return new BigDecimal(number.toString()).toPlainString();
        }

        if (value instanceof String s) {
            try {
                return new BigDecimal(s).stripTrailingZeros().toPlainString();
            } catch (NumberFormatException ignored) {}
        }

        throw new BusinessException(
                ErrorCode.INVALID_FLAG_VALUE_TYPE,
                "Value type NUMBER expects a numeric value, but got: %s (%s)"
                        .formatted(value, value.getClass().getSimpleName()));
    }

    private String validateBoolean(Object value) {
        if (value instanceof Boolean b) {
            return b.toString();
        }

        if (value instanceof String s) {
            if ("true".equalsIgnoreCase(s) || "false".equalsIgnoreCase(s)) {
                return s.toLowerCase();
            }
        }

        throw new BusinessException(
                ErrorCode.INVALID_FLAG_VALUE_TYPE,
                "Value type BOOLEAN expects true/false, but got: %s (%s)"
                        .formatted(value, value.getClass().getSimpleName()));
    }

    public Object deserialize(String storedValue, FeatureFlag.ValueType valueType) {
        return switch (valueType) {
            case STRING -> storedValue;
            case NUMBER -> new BigDecimal(storedValue);
            case BOOLEAN -> Boolean.parseBoolean(storedValue);
        };
    }
}
