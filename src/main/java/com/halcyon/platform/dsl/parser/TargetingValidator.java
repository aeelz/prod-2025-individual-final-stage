package com.halcyon.platform.dsl.parser;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.dsl.model.ComparisonNode;
import com.halcyon.platform.dsl.model.LogicalNode;
import com.halcyon.platform.dsl.model.LogicalOperator;
import com.halcyon.platform.dsl.model.TargetingNode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class TargetingValidator {

    private static final int MAX_DEPTH = 10;
    private static final int MAX_CONDITIONS = 50;

    public List<String> validate(TargetingNode node) {
        List<String> errors = new ArrayList<>();
        int[] conditionCount = { 0 };
        validateNode(node, 0, errors, conditionCount);

        if (conditionCount[0] > MAX_CONDITIONS) {
            errors.add(
                    "Too many conditions %s (max: %s)"
                            .formatted(conditionCount[0], MAX_CONDITIONS));
        }

        return errors;
    }

    public void validateOrThrow(TargetingNode node) {
        List<String> errors = validate(node);
        if (!errors.isEmpty()) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Invalid targeting rules: %s"
                            .formatted(String.join("; ", errors)));
        }
    }

    private void validateNode(TargetingNode node, int depth, List<String> errors, int[] count) {
        if (depth > MAX_DEPTH) {
            errors.add("Nesting depth exceeds maximum of " + MAX_DEPTH);
            return;
        }

        switch (node) {
            case LogicalNode logical -> validateLogical(logical, depth, errors, count);
            case ComparisonNode comparisonNode -> validateComparison(comparisonNode, errors, count);
        }
    }

    private void validateLogical(LogicalNode node, int depth, List<String> errors, int[] count) {
        if (node.conditions().isEmpty()) {
            errors.add(node.operator() + " must have at least one condition");
        }

        if (node.operator() == LogicalOperator.NOT && node.conditions().size() != 1) {
            errors.add("NOT must have exactly one condition, found: " + node.conditions().size());
        }

        for (TargetingNode child : node.conditions()) {
            validateNode(child, depth + 1, errors, count);
        }
    }

    @SuppressWarnings("unchecked")
    private void validateComparison(ComparisonNode node, List<String> errors, int[] count) {
        count[0]++;

        if (node.attribute().isBlank()) {
            errors.add("Comparison attribute must not be blank");
        }

        if (node.operator().isCollectionOperator()) {
            if (!(node.value() instanceof Collection)) {
                errors.add(
                        "Operator %s for attribute '%s' requires a list value"
                                .formatted(node.operator().symbol(), node.attribute()));
            }
        }
    }
}
