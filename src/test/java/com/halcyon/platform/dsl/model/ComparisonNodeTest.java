package com.halcyon.platform.dsl.model;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ComparisonNode validation")
class ComparisonNodeTest {

    @Test
    @DisplayName("null attribute → throws")
    void nullAttribute() {
        assertThatThrownBy(() -> new ComparisonNode(null, ComparisonOperator.EQUALS, "v"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("attribute must not be blank");
    }

    @Test
    @DisplayName("blank attribute → throws")
    void blankAttribute() {
        assertThatThrownBy(() -> new ComparisonNode("  ", ComparisonOperator.EQUALS, "v"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("attribute must not be blank");
    }

    @Test
    @DisplayName("null operator → throws")
    void nullOperator() {
        assertThatThrownBy(() -> new ComparisonNode("attr", null, "v"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("operator must not be null");
    }

    @Test
    @DisplayName("null value → throws")
    void nullValue() {
        assertThatThrownBy(() -> new ComparisonNode("attr", ComparisonOperator.EQUALS, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("value must not be null");
    }
}
