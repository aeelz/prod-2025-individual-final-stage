package com.halcyon.platform.dsl.parser;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.dsl.model.*;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TargetingParser {

    private final ObjectMapper objectMapper;

    public TargetingNode parse(String json) {
        if (json == null || json.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_DSL_SYNTAX, "Targeting rules JSON must not be empty");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.INVALID_DSL_SYNTAX, "Invalid JSON: " + e.getOriginalMessage());
        }

        return parseNode(root, "$");
    }

    public TargetingNode parse(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            throw new BusinessException(ErrorCode.INVALID_DSL_SYNTAX, "Targeting rules node must not be null");
        }

        return parseNode(node, "$");
    }

    private TargetingNode parseNode(JsonNode node, String path) {
        if (!node.isObject()) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Expected JSON object at %s, got: %s"
                            .formatted(path, node.getNodeType()));
        }

        if (node.has("op")) {
            return parseLogicalNode(node, path);
        } else if (node.has("attribute")) {
            return parseComparisonNode(node, path);
        }

        throw new BusinessException(
                ErrorCode.INVALID_DSL_SYNTAX,
                "Node at %s must have either 'op' (logical) or 'attribute' (comparison) field. Found keys: %s"
                        .formatted(path, iterableToString(node.fieldNames())));
    }

    private LogicalNode parseLogicalNode(JsonNode node, String path) {
        String opStr = node.get("op").asText();
        LogicalOperator operator;
        try {
            operator = LogicalOperator.parse(opStr);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Invalid logical operator at %s. op: %s"
                            .formatted(path, e.getMessage()));
        }

        JsonNode conditionsNode = node.get("conditions");
        if (conditionsNode == null || conditionsNode.isNull()) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Logical node at %s must have 'conditions' array"
                            .formatted(path));
        }

        if (!conditionsNode.isArray()) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Logical node at %s: 'conditions' must be an array"
                            .formatted(path));
        }

        ArrayNode conditionsArray = (ArrayNode) conditionsNode;
        if (conditionsArray.isEmpty()) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Logical node at %s must have at least one condition"
                            .formatted(path));
        }

        if (operator == LogicalOperator.NOT && conditionsArray.size() != 1) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "NOT operator at %s must have exactly one condition"
                            .formatted(path));
        }

        List<TargetingNode> children = new ArrayList<>();
        for (int i = 0; i < conditionsArray.size(); i++) {
            children.add(parseNode(conditionsArray.get(i), path + ".conditions[" + i + "]"));
        }

        return new LogicalNode(operator, children);
    }

    private ComparisonNode parseComparisonNode(JsonNode node, String path) {
        JsonNode attrNode = node.get("attribute");
        validateAttributeNode(attrNode, path);
        String attribute = attrNode.asText();

        JsonNode operatorNode = node.get("operator");
        validateOperatorNode(operatorNode, path);

        ComparisonOperator operator;
        try {
            operator = ComparisonOperator.parse(operatorNode.asText());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Invalid comparison operator at %s. operator: %s"
                            .formatted(path, e.getMessage()));
        }

        JsonNode valueNode = node.get("value");
        validateValueNode(valueNode, path);

        if (operator.isCollectionOperator()) {
            validateValueIsArray(valueNode, path, operator);
            List<String> values = new ArrayList<>();
            for (JsonNode item : valueNode) {
                values.add(item.asText());
            }
            return new ComparisonNode(attribute, operator, values);
        }

        Object value = extractScalarValue(valueNode);
        return new ComparisonNode(attribute, operator, value);
    }

    private void validateAttributeNode(JsonNode attrNode, String path) {
        if (attrNode == null || !attrNode.isTextual()) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Comparison node at %s must have a non-empty 'attribute' string"
                            .formatted(path));
        }
    }

    private void validateOperatorNode(JsonNode operatorNode, String path) {
        if (operatorNode == null || !operatorNode.isTextual()) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Comparison node at %s must have a non-empty 'operator' string"
                            .formatted(path));
        }
    }

    private void validateValueNode(JsonNode valueNode, String path) {
        if (valueNode == null || valueNode.isNull()) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Comparison node at %s must have a non-null 'value'"
                            .formatted(path));
        }
    }

    private void validateValueIsArray(JsonNode valueNode, String path, ComparisonOperator operator) {
        if (!valueNode.isArray()) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Operator %s at %s required 'value' to be an array"
                            .formatted(operator.symbol(), path));
        }
    }

    private Object extractScalarValue(JsonNode node) {
        if (node.isBoolean()) {
            return node.asBoolean();
        }

        return node.asText();
    }

    private String iterableToString(Iterator<String> iterator) {
        List<String> names = new ArrayList<>();
        iterator.forEachRemaining(names::add);
        return names.toString();
    }
}
