package com.halcyon.platform.dsl.evaluator;

import com.halcyon.platform.dsl.model.ComparisonNode;
import com.halcyon.platform.dsl.model.LogicalNode;
import com.halcyon.platform.dsl.model.TargetingNode;
import java.util.Collection;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class TargetingEvaluator {

    public boolean evaluate(TargetingNode node, Map<String, Object> attributes) {
        return switch (node) {
            case LogicalNode logical -> evaluateLogical(logical, attributes);
            case ComparisonNode comparison -> evaluateComparison(comparison, attributes);
        };
    }

    private boolean evaluateLogical(LogicalNode node, Map<String, Object> attributes) {
        return switch (node.operator()) {
            case AND -> node.conditions().stream().allMatch(c -> evaluate(c, attributes));
            case OR -> node.conditions().stream().anyMatch(c -> evaluate(c, attributes));
            case NOT -> !evaluate(node.conditions().getFirst(), attributes);
        };
    }

    private boolean evaluateComparison(ComparisonNode node, Map<String, Object> attributes) {
        Object actualRow = attributes.get(node.attribute());

        if (actualRow == null) {
            log.trace("Targeting: attribute '{}' is missing -> false", node.attribute());
            return false;
        }

        String actual = String.valueOf(actualRow);

        return switch (node.operator()) {
            case EQUALS -> evaluateEquals(actual, node.value());
            case NOT_EQUALS -> !evaluateEquals(actual, node.value());
            case IN -> evaluateIn(actual, node.value());
            case NOT_IN -> !evaluateIn(actual, node.value());
            case GREATER_THAN -> evaluateOrdering(actual, node.value()) > 0;
            case GREATER_THAN_OR_EQUAL -> evaluateOrdering(actual, node.value()) >= 0;
            case LESS_THAN -> evaluateOrdering(actual, node.value()) < 0;
            case LESS_THAN_OR_EQUAL -> evaluateOrdering(actual, node.value()) <= 0;
        };
    }

    private boolean evaluateEquals(String actual, Object expected) {
        if (expected instanceof Boolean boolVal) {
            return ValueComparator.equals(actual, boolVal.toString());
        }

        return ValueComparator.equals(actual, String.valueOf(expected));
    }

    @SuppressWarnings("unchecked")
    private Boolean evaluateIn(String actual, Object expected) {
        if (expected instanceof Collection<?> collection) {
            return collection.stream()
                    .map(String::valueOf)
                    .anyMatch(item -> ValueComparator.equals(actual, item));
        }

        return ValueComparator.equals(actual, String.valueOf(expected));
    }

    private int evaluateOrdering(String actual, Object expected) {
        if (expected instanceof Boolean) {
            log.warn("Targeting: ordering comparison with boolean value is not meaningful");
            return ValueComparator.equals(actual, expected.toString())
                    ? 0
                    : -1;
        }

        return ValueComparator.compare(actual, String.valueOf(expected));
    }
}
