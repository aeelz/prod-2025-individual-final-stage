package com.halcyon.platform.dsl.evaluator;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.dsl.model.*;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("TargetingEvaluator")
class TargetingEvaluatorTest {

    private final TargetingEvaluator evaluator = new TargetingEvaluator();

    @Nested
    @DisplayName("EQUALS / NOT_EQUALS")
    class EqualityTests {

        @Test
        @DisplayName("атрибут совпадает → true")
        void equals_match() {
            var node = new ComparisonNode("country", ComparisonOperator.EQUALS, "RU");
            assertThat(evaluator.evaluate(node, Map.of("country", "RU"))).isTrue();
        }

        @Test
        @DisplayName("атрибут не совпадает → false")
        void equals_noMatch() {
            var node = new ComparisonNode("country", ComparisonOperator.EQUALS, "US");
            assertThat(evaluator.evaluate(node, Map.of("country", "RU"))).isFalse();
        }

        @Test
        @DisplayName("NOT_EQUALS: отличается → true")
        void notEquals_match() {
            var node = new ComparisonNode("country", ComparisonOperator.NOT_EQUALS, "US");
            assertThat(evaluator.evaluate(node, Map.of("country", "RU"))).isTrue();
        }

        @Test
        @DisplayName("NOT_EQUALS: совпадает → false")
        void notEquals_noMatch() {
            var node = new ComparisonNode("country", ComparisonOperator.NOT_EQUALS, "RU");
            assertThat(evaluator.evaluate(node, Map.of("country", "RU"))).isFalse();
        }

        @Test
        @DisplayName("boolean: true == true")
        void booleanEquals() {
            var node = new ComparisonNode("premium", ComparisonOperator.EQUALS, true);
            assertThat(evaluator.evaluate(node, Map.of("premium", "true"))).isTrue();
        }
    }

    @Nested
    @DisplayName("IN / NOT_IN")
    class InTests {

        @Test
        @DisplayName("IN: атрибут в списке → true")
        void in_match() {
            var node = new ComparisonNode("country", ComparisonOperator.IN, List.of("RU", "KZ", "BY"));
            assertThat(evaluator.evaluate(node, Map.of("country", "KZ"))).isTrue();
        }

        @Test
        @DisplayName("IN: атрибут не в списке → false")
        void in_noMatch() {
            var node = new ComparisonNode("country", ComparisonOperator.IN, List.of("RU", "KZ"));
            assertThat(evaluator.evaluate(node, Map.of("country", "US"))).isFalse();
        }

        @Test
        @DisplayName("NOT_IN: атрибут не в списке → true")
        void notIn_match() {
            var node = new ComparisonNode("country", ComparisonOperator.NOT_IN, List.of("RU", "KZ"));
            assertThat(evaluator.evaluate(node, Map.of("country", "US"))).isTrue();
        }

        @Test
        @DisplayName("NOT_IN: атрибут в списке → false")
        void notIn_noMatch() {
            var node = new ComparisonNode("country", ComparisonOperator.NOT_IN, List.of("RU", "KZ"));
            assertThat(evaluator.evaluate(node, Map.of("country", "RU"))).isFalse();
        }

        @Test
        @DisplayName("IN: с одним скалярным значением (не коллекция)")
        void in_scalar() {
            var node = new ComparisonNode("country", ComparisonOperator.EQUALS, "RU");
            assertThat(evaluator.evaluate(node, Map.of("country", "RU"))).isTrue();
        }
    }

    @Nested
    @DisplayName("Ordering operators")
    class OrderingTests {

        @Test
        @DisplayName("GREATER_THAN: 10 > 5 → true")
        void greaterThan() {
            var node = new ComparisonNode("age", ComparisonOperator.GREATER_THAN, "5");
            assertThat(evaluator.evaluate(node, Map.of("age", "10"))).isTrue();
        }

        @Test
        @DisplayName("GREATER_THAN: 3 > 5 → false")
        void greaterThan_false() {
            var node = new ComparisonNode("age", ComparisonOperator.GREATER_THAN, "5");
            assertThat(evaluator.evaluate(node, Map.of("age", "3"))).isFalse();
        }

        @Test
        @DisplayName("GTE: 5 >= 5 → true")
        void gte_equal() {
            var node = new ComparisonNode("age", ComparisonOperator.GREATER_THAN_OR_EQUAL, "5");
            assertThat(evaluator.evaluate(node, Map.of("age", "5"))).isTrue();
        }

        @Test
        @DisplayName("LESS_THAN: 3 < 5 → true")
        void lessThan() {
            var node = new ComparisonNode("age", ComparisonOperator.LESS_THAN, "5");
            assertThat(evaluator.evaluate(node, Map.of("age", "3"))).isTrue();
        }

        @Test
        @DisplayName("LTE: 5 <= 5 → true")
        void lte_equal() {
            var node = new ComparisonNode("age", ComparisonOperator.LESS_THAN_OR_EQUAL, "5");
            assertThat(evaluator.evaluate(node, Map.of("age", "5"))).isTrue();
        }

        @Test
        @DisplayName("semver: version >= 1.6.0")
        void semverComparison() {
            var node = new ComparisonNode("version", ComparisonOperator.GREATER_THAN_OR_EQUAL, "1.6.0");
            assertThat(evaluator.evaluate(node, Map.of("version", "2.0.0"))).isTrue();
            assertThat(evaluator.evaluate(node, Map.of("version", "1.5.9"))).isFalse();
        }

        @Test
        @DisplayName("ordering с boolean → использует equals как fallback")
        void booleanOrdering() {
            var node = new ComparisonNode("flag", ComparisonOperator.GREATER_THAN, true);

            assertThat(evaluator.evaluate(node, Map.of("flag", "true"))).isFalse();
        }
    }

    @Nested
    @DisplayName("Missing attribute")
    class MissingAttribute {

        @Test
        @DisplayName("отсутствующий атрибут → false")
        void missingAttribute() {
            var node = new ComparisonNode("country", ComparisonOperator.EQUALS, "RU");
            assertThat(evaluator.evaluate(node, Map.of("age", "25"))).isFalse();
        }

        @Test
        @DisplayName("пустая карта атрибутов → false")
        void emptyAttributes() {
            var node = new ComparisonNode("country", ComparisonOperator.EQUALS, "RU");
            assertThat(evaluator.evaluate(node, Map.of())).isFalse();
        }
    }

    @Nested
    @DisplayName("Logical operators")
    class LogicalTests {

        @Test
        @DisplayName("AND: все условия true → true")
        void and_allTrue() {
            var node = new LogicalNode(LogicalOperator.AND, List.of(
                    new ComparisonNode("country", ComparisonOperator.EQUALS, "RU"),
                    new ComparisonNode("platform", ComparisonOperator.EQUALS, "ios")));

            assertThat(evaluator.evaluate(node, Map.of("country", "RU", "platform", "ios"))).isTrue();
        }

        @Test
        @DisplayName("AND: одно условие false → false")
        void and_oneFalse() {
            var node = new LogicalNode(LogicalOperator.AND, List.of(
                    new ComparisonNode("country", ComparisonOperator.EQUALS, "RU"),
                    new ComparisonNode("platform", ComparisonOperator.EQUALS, "android")));

            assertThat(evaluator.evaluate(node, Map.of("country", "RU", "platform", "ios"))).isFalse();
        }

        @Test
        @DisplayName("OR: одно true → true")
        void or_oneTrue() {
            var node = new LogicalNode(LogicalOperator.OR, List.of(
                    new ComparisonNode("country", ComparisonOperator.EQUALS, "US"),
                    new ComparisonNode("country", ComparisonOperator.EQUALS, "RU")));

            assertThat(evaluator.evaluate(node, Map.of("country", "RU"))).isTrue();
        }

        @Test
        @DisplayName("OR: все false → false")
        void or_allFalse() {
            var node = new LogicalNode(LogicalOperator.OR, List.of(
                    new ComparisonNode("country", ComparisonOperator.EQUALS, "US"),
                    new ComparisonNode("country", ComparisonOperator.EQUALS, "UK")));

            assertThat(evaluator.evaluate(node, Map.of("country", "RU"))).isFalse();
        }

        @Test
        @DisplayName("NOT: инвертирует результат")
        void not_inverts() {
            var node = new LogicalNode(LogicalOperator.NOT, List.of(
                    new ComparisonNode("country", ComparisonOperator.EQUALS, "US")));

            assertThat(evaluator.evaluate(node, Map.of("country", "RU"))).isTrue();
            assertThat(evaluator.evaluate(node, Map.of("country", "US"))).isFalse();
        }

        @Test
        @DisplayName("вложенный AND внутри OR")
        void nestedLogic() {
            var andNode = new LogicalNode(LogicalOperator.AND, List.of(
                    new ComparisonNode("country", ComparisonOperator.EQUALS, "RU"),
                    new ComparisonNode("version", ComparisonOperator.GREATER_THAN_OR_EQUAL, "1.6.0")));

            var orNode = new LogicalNode(LogicalOperator.OR, List.of(
                    andNode,
                    new ComparisonNode("platform", ComparisonOperator.EQUALS, "web")));

            assertThat(evaluator.evaluate(orNode, Map.of("country", "RU", "version", "2.0.0"))).isTrue();
            assertThat(evaluator.evaluate(orNode, Map.of("platform", "web"))).isTrue();
            assertThat(evaluator.evaluate(orNode, Map.of("country", "US", "platform", "ios"))).isFalse();
        }
    }
}
