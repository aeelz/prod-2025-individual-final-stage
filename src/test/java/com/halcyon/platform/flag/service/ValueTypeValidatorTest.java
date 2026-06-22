package com.halcyon.platform.flag.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("ValueTypeValidator")
class ValueTypeValidatorTest {

    private final ValueTypeValidator validator = new ValueTypeValidator();

    @Nested
    @DisplayName("STRING type")
    class StringType {

        @Test
        @DisplayName("valid string → returns as-is")
        void validString() {
            String result = validator.validateAndSerialize("hello", FeatureFlag.ValueType.STRING);
            assertThat(result).isEqualTo("hello");
        }

        @Test
        @DisplayName("non-string value → INVALID_FLAG_VALUE_TYPE")
        void nonString_throws() {
            assertThatThrownBy(() -> validator.validateAndSerialize(42, FeatureFlag.ValueType.STRING))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_FLAG_VALUE_TYPE);
        }

        @Test
        @DisplayName("boolean value is not a string → throws")
        void booleanNotString() {
            assertThatThrownBy(() -> validator.validateAndSerialize(true, FeatureFlag.ValueType.STRING))
                    .isInstanceOf(BusinessException.class);
        }
    }

    @Nested
    @DisplayName("NUMBER type")
    class NumberType {

        @Test
        @DisplayName("Integer → serialized as plain string")
        void integerValue() {
            String result = validator.validateAndSerialize(42, FeatureFlag.ValueType.NUMBER);
            assertThat(result).isEqualTo("42");
        }

        @Test
        @DisplayName("Double → serialized as plain string")
        void doubleValue() {
            String result = validator.validateAndSerialize(3.14, FeatureFlag.ValueType.NUMBER);
            assertThat(new BigDecimal(result)).isEqualByComparingTo(new BigDecimal("3.14"));
        }

        @Test
        @DisplayName("String parseable as number → serialized")
        void stringNumber() {
            String result = validator.validateAndSerialize("99.5", FeatureFlag.ValueType.NUMBER);
            assertThat(new BigDecimal(result)).isEqualByComparingTo(new BigDecimal("99.5"));
        }

        @Test
        @DisplayName("trailing zeros stripped: '100.00' → '1E+2' or '100'")
        void trailingZerosStripped() {
            String result = validator.validateAndSerialize("100.00", FeatureFlag.ValueType.NUMBER);
            assertThat(new BigDecimal(result)).isEqualByComparingTo(new BigDecimal("100"));
        }

        @Test
        @DisplayName("non-numeric string → INVALID_FLAG_VALUE_TYPE")
        void nonNumericString_throws() {
            assertThatThrownBy(() -> validator.validateAndSerialize("abc", FeatureFlag.ValueType.NUMBER))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_FLAG_VALUE_TYPE);
        }

        @Test
        @DisplayName("boolean is not a number → throws")
        void booleanNotNumber() {
            assertThatThrownBy(() -> validator.validateAndSerialize(true, FeatureFlag.ValueType.NUMBER))
                    .isInstanceOf(BusinessException.class);
        }
    }

    @Nested
    @DisplayName("BOOLEAN type")
    class BooleanType {

        @Test
        @DisplayName("Boolean true → 'true'")
        void booleanTrue() {
            assertThat(validator.validateAndSerialize(true, FeatureFlag.ValueType.BOOLEAN)).isEqualTo("true");
        }

        @Test
        @DisplayName("Boolean false → 'false'")
        void booleanFalse() {
            assertThat(validator.validateAndSerialize(false, FeatureFlag.ValueType.BOOLEAN)).isEqualTo("false");
        }

        @Test
        @DisplayName("String 'TRUE' → 'true' (case-insensitive)")
        void stringTrueUpperCase() {
            assertThat(validator.validateAndSerialize("TRUE", FeatureFlag.ValueType.BOOLEAN)).isEqualTo("true");
        }

        @Test
        @DisplayName("String 'False' → 'false' (case-insensitive)")
        void stringFalseMixedCase() {
            assertThat(validator.validateAndSerialize("False", FeatureFlag.ValueType.BOOLEAN)).isEqualTo("false");
        }

        @Test
        @DisplayName("non-boolean string → INVALID_FLAG_VALUE_TYPE")
        void nonBooleanString_throws() {
            assertThatThrownBy(() -> validator.validateAndSerialize("yes", FeatureFlag.ValueType.BOOLEAN))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_FLAG_VALUE_TYPE);
        }

        @Test
        @DisplayName("number is not a boolean → throws")
        void numberNotBoolean() {
            assertThatThrownBy(() -> validator.validateAndSerialize(1, FeatureFlag.ValueType.BOOLEAN))
                    .isInstanceOf(BusinessException.class);
        }
    }

    @Nested
    @DisplayName("deserialize")
    class Deserialize {

        @Test
        @DisplayName("STRING → returns raw string")
        void deserializeString() {
            assertThat(validator.deserialize("hello", FeatureFlag.ValueType.STRING)).isEqualTo("hello");
        }

        @Test
        @DisplayName("NUMBER → returns BigDecimal")
        void deserializeNumber() {
            Object result = validator.deserialize("42", FeatureFlag.ValueType.NUMBER);
            assertThat(result).isInstanceOf(BigDecimal.class);
            assertThat((BigDecimal) result).isEqualByComparingTo(new BigDecimal("42"));
        }

        @Test
        @DisplayName("BOOLEAN → returns Boolean")
        void deserializeBoolean() {
            assertThat(validator.deserialize("true", FeatureFlag.ValueType.BOOLEAN)).isEqualTo(true);
            assertThat(validator.deserialize("false", FeatureFlag.ValueType.BOOLEAN)).isEqualTo(false);
        }
    }
}
