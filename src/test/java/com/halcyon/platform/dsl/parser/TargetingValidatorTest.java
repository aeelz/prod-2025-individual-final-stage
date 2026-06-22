package com.halcyon.platform.dsl.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.dsl.model.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("TargetingValidator")
class TargetingValidatorTest {

    private final TargetingValidator validator = new TargetingValidator();

    @Nested
    @DisplayName("valid rules")
    class ValidRules {

        @Test
        @DisplayName("simple comparison → no errors")
        void simpleComparison() {
            var node = new ComparisonNode("country", ComparisonOperator.EQUALS, "RU");
            assertThat(validator.validate(node)).isEmpty();
        }

        @Test
        @DisplayName("AND with two conditions → no errors")
        void andNode() {
            var node = new LogicalNode(LogicalOperator.AND, List.of(
                    new ComparisonNode("country", ComparisonOperator.EQUALS, "RU"),
                    new ComparisonNode("platform", ComparisonOperator.IN, List.of("ios", "android"))));
            assertThat(validator.validate(node)).isEmpty();
        }

        @Test
        @DisplayName("NOT with one condition → no errors")
        void notNode() {
            var node = new LogicalNode(LogicalOperator.NOT, List.of(
                    new ComparisonNode("banned", ComparisonOperator.EQUALS, "true")));
            assertThat(validator.validate(node)).isEmpty();
        }
    }

    @Nested
    @DisplayName("depth limit")
    class DepthLimit {

        @Test
        @DisplayName("nesting > 10 → error")
        void exceedsMaxDepth() {
            TargetingNode node = new ComparisonNode("x", ComparisonOperator.EQUALS, "v");
            for (int i = 0; i < 12; i++) {
                node = new LogicalNode(LogicalOperator.AND, List.of(node));
            }
            List<String> errors = validator.validate(node);
            assertThat(errors).anyMatch(e -> e.contains("depth"));
        }
    }

    @Nested
    @DisplayName("condition count limit")
    class ConditionCount {

        @Test
        @DisplayName("> 50 conditions → error")
        void exceedsMaxConditions() {
            List<TargetingNode> conditions = new ArrayList<>();
            for (int i = 0; i < 51; i++) {
                conditions.add(new ComparisonNode("attr" + i, ComparisonOperator.EQUALS, "v"));
            }
            var node = new LogicalNode(LogicalOperator.OR, conditions);
            List<String> errors = validator.validate(node);
            assertThat(errors).anyMatch(e -> e.contains("Too many conditions"));
        }
    }

    @Nested
    @DisplayName("collection operator validation")
    class CollectionOperator {

        @Test
        @DisplayName("IN with non-list value → error")
        void inWithScalar() {
            var node = new ComparisonNode("country", ComparisonOperator.IN, "RU");
            List<String> errors = validator.validate(node);
            assertThat(errors).anyMatch(e -> e.contains("requires a list"));
        }

        @Test
        @DisplayName("NOT_IN with non-list value → error")
        void notInWithScalar() {
            var node = new ComparisonNode("country", ComparisonOperator.NOT_IN, "RU");
            List<String> errors = validator.validate(node);
            assertThat(errors).anyMatch(e -> e.contains("requires a list"));
        }
    }

    @Nested
    @DisplayName("validateOrThrow")
    class ValidateOrThrow {

        @Test
        @DisplayName("valid node → no exception")
        void validNode_noException() {
            var node = new ComparisonNode("a", ComparisonOperator.EQUALS, "b");
            validator.validateOrThrow(node);
        }

        @Test
        @DisplayName("invalid node → BusinessException with INVALID_DSL_SYNTAX")
        void invalidNode_throws() {
            var node = new ComparisonNode("country", ComparisonOperator.IN, "scalar");
            assertThatThrownBy(() -> validator.validateOrThrow(node))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }
    }
}
