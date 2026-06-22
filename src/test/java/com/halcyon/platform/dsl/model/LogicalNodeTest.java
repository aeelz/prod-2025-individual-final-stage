package com.halcyon.platform.dsl.model;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("LogicalNode validation")
class LogicalNodeTest {

    @Test
    @DisplayName("null operator → throws")
    void nullOperator() {
        assertThatThrownBy(() -> new LogicalNode(null, List.of(
                new ComparisonNode("a", ComparisonOperator.EQUALS, "1"))))
                        .isInstanceOf(BusinessException.class)
                        .hasMessageContaining("Logical operator must not be null");
    }

    @Test
    @DisplayName("null conditions → throws")
    void nullConditions() {
        assertThatThrownBy(() -> new LogicalNode(LogicalOperator.AND, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("at least one condition");
    }

    @Test
    @DisplayName("NOT with two conditions → throws")
    void notWithTwoConditions() {
        assertThatThrownBy(() -> new LogicalNode(LogicalOperator.NOT, List.of(
                new ComparisonNode("a", ComparisonOperator.EQUALS, "1"),
                new ComparisonNode("b", ComparisonOperator.EQUALS, "2"))))
                        .isInstanceOf(BusinessException.class)
                        .hasMessageContaining("NOT operator must have exactly one condition");
    }

    @Test
    @DisplayName("conditions list is immutable copy")
    void immutableCopy() {
        LogicalNode node = new LogicalNode(LogicalOperator.AND, List.of(
                new ComparisonNode("a", ComparisonOperator.EQUALS, "1")));

        assertThatThrownBy(() -> node.conditions().add(
                new ComparisonNode("b", ComparisonOperator.EQUALS, "2")))
                        .isInstanceOf(UnsupportedOperationException.class);
    }
}
