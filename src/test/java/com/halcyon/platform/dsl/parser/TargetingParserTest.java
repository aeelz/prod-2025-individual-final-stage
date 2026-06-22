package com.halcyon.platform.dsl.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.dsl.model.*;
import java.util.Collection;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("TargetingParser")
class TargetingParserTest {

    private final TargetingParser parser = new TargetingParser(new ObjectMapper());

    @Nested
    @DisplayName("comparison node parsing")
    class ComparisonParsing {

        @Test
        @DisplayName("simple EQUALS comparison")
        void simpleEquals() {
            String json = """
                    {"attribute":"country","operator":"==","value":"RU"}
                    """;
            TargetingNode node = parser.parse(json);

            assertThat(node).isInstanceOf(ComparisonNode.class);
            ComparisonNode comp = (ComparisonNode) node;
            assertThat(comp.attribute()).isEqualTo("country");
            assertThat(comp.operator()).isEqualTo(ComparisonOperator.EQUALS);
            assertThat(comp.value()).isEqualTo("RU");
        }

        @Test
        @DisplayName("IN operator with array value")
        void inOperator() {
            String json = """
                    {"attribute":"country","operator":"IN","value":["RU","KZ","BY"]}
                    """;
            TargetingNode node = parser.parse(json);
            ComparisonNode comp = (ComparisonNode) node;

            assertThat(comp.operator()).isEqualTo(ComparisonOperator.IN);
            assertThat(comp.value()).isInstanceOf(Collection.class);
            assertThat(((Collection<?>) comp.value()).stream().map(Object::toString).toList())
                    .containsExactly("RU", "KZ", "BY");
        }

        @Test
        @DisplayName("NOT_IN operator")
        void notInOperator() {
            String json = """
                    {"attribute":"country","operator":"NOT_IN","value":["US","UK"]}
                    """;
            ComparisonNode comp = (ComparisonNode) parser.parse(json);
            assertThat(comp.operator()).isEqualTo(ComparisonOperator.NOT_IN);
        }

        @Test
        @DisplayName("boolean value preserved")
        void booleanValue() {
            String json = """
                    {"attribute":"premium","operator":"==","value":true}
                    """;
            ComparisonNode comp = (ComparisonNode) parser.parse(json);
            assertThat(comp.value()).isEqualTo(true);
        }

        @Test
        @DisplayName("ordering operators: >, >=, <, <=")
        void orderingOperators() {
            for (String op : new String[] { ">", ">=", "<", "<=" }) {
                String json = """
                        {"attribute":"age","operator":"%s","value":"25"}
                        """.formatted(op);
                ComparisonNode comp = (ComparisonNode) parser.parse(json);
                assertThat(comp.operator()).isNotNull();
            }
        }
    }

    @Nested
    @DisplayName("logical node parsing")
    class LogicalParsing {

        @Test
        @DisplayName("AND with two conditions")
        void andNode() {
            String json = """
                    {
                      "op": "AND",
                      "conditions": [
                        {"attribute":"country","operator":"==","value":"RU"},
                        {"attribute":"platform","operator":"==","value":"ios"}
                      ]
                    }
                    """;
            TargetingNode node = parser.parse(json);
            assertThat(node).isInstanceOf(LogicalNode.class);
            LogicalNode logical = (LogicalNode) node;
            assertThat(logical.operator()).isEqualTo(LogicalOperator.AND);
            assertThat(logical.conditions()).hasSize(2);
        }

        @Test
        @DisplayName("NOT with one condition")
        void notNode() {
            String json = """
                    {
                      "op": "NOT",
                      "conditions": [
                        {"attribute":"banned","operator":"==","value":true}
                      ]
                    }
                    """;
            LogicalNode node = (LogicalNode) parser.parse(json);
            assertThat(node.operator()).isEqualTo(LogicalOperator.NOT);
            assertThat(node.conditions()).hasSize(1);
        }

        @Test
        @DisplayName("nested logical nodes")
        void nestedLogical() {
            String json = """
                    {
                      "op": "OR",
                      "conditions": [
                        {
                          "op": "AND",
                          "conditions": [
                            {"attribute":"country","operator":"==","value":"RU"},
                            {"attribute":"version","operator":">=","value":"1.6.0"}
                          ]
                        },
                        {"attribute":"platform","operator":"==","value":"web"}
                      ]
                    }
                    """;
            LogicalNode root = (LogicalNode) parser.parse(json);
            assertThat(root.operator()).isEqualTo(LogicalOperator.OR);
            assertThat(root.conditions()).hasSize(2);
            assertThat(root.conditions().getFirst()).isInstanceOf(LogicalNode.class);
        }
    }

    @Nested
    @DisplayName("error cases")
    class ErrorCases {

        @Test
        @DisplayName("null JSON → INVALID_DSL_SYNTAX")
        void nullJson() {
            assertThatThrownBy(() -> parser.parse((String) null))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("blank JSON → INVALID_DSL_SYNTAX")
        void blankJson() {
            assertThatThrownBy(() -> parser.parse("  "))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("invalid JSON → INVALID_DSL_SYNTAX")
        void invalidJson() {
            assertThatThrownBy(() -> parser.parse("{bad"))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("node without op or attribute → INVALID_DSL_SYNTAX")
        void unknownNodeType() {
            assertThatThrownBy(() -> parser.parse("""
                    {"foo":"bar"}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("logical node without conditions → INVALID_DSL_SYNTAX")
        void logicalNoConditions() {
            assertThatThrownBy(() -> parser.parse("""
                    {"op":"AND"}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("logical node with empty conditions → INVALID_DSL_SYNTAX")
        void logicalEmptyConditions() {
            assertThatThrownBy(() -> parser.parse("""
                    {"op":"AND","conditions":[]}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("NOT with two conditions → INVALID_DSL_SYNTAX")
        void notTwoConditions() {
            assertThatThrownBy(() -> parser.parse("""
                    {"op":"NOT","conditions":[
                      {"attribute":"a","operator":"==","value":"1"},
                      {"attribute":"b","operator":"==","value":"2"}
                    ]}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("unknown logical operator → INVALID_DSL_SYNTAX")
        void unknownLogicalOp() {
            assertThatThrownBy(() -> parser.parse("""
                    {"op":"XOR","conditions":[{"attribute":"a","operator":"==","value":"1"}]}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("unknown comparison operator → INVALID_DSL_SYNTAX")
        void unknownComparisonOp() {
            assertThatThrownBy(() -> parser.parse("""
                    {"attribute":"a","operator":"LIKE","value":"1"}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("IN with non-array value → INVALID_DSL_SYNTAX")
        void inNonArray() {
            assertThatThrownBy(() -> parser.parse("""
                    {"attribute":"a","operator":"IN","value":"single"}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("comparison without value → INVALID_DSL_SYNTAX")
        void missingValue() {
            assertThatThrownBy(() -> parser.parse("""
                    {"attribute":"a","operator":"=="}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("non-object node → INVALID_DSL_SYNTAX")
        void nonObject() {
            assertThatThrownBy(() -> parser.parse("""
                    "just a string"
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("comparison without operator → INVALID_DSL_SYNTAX")
        void missingOperator() {
            assertThatThrownBy(() -> parser.parse("""
                    {"attribute":"a","value":"1"}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("logical node with null conditions field → INVALID_DSL_SYNTAX")
        void logicalNullConditions() {
            assertThatThrownBy(() -> parser.parse("""
                    {"op":"AND","conditions":null}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("comparison with non-textual attribute → INVALID_DSL_SYNTAX")
        void nonTextualAttribute() {
            assertThatThrownBy(() -> parser.parse("""
                    {"attribute":123,"operator":"==","value":"1"}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("comparison with non-textual operator → INVALID_DSL_SYNTAX")
        void nonTextualOperator() {
            assertThatThrownBy(() -> parser.parse("""
                    {"attribute":"a","operator":42,"value":"1"}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("comparison with null value → INVALID_DSL_SYNTAX")
        void nullValue() {
            assertThatThrownBy(() -> parser.parse("""
                    {"attribute":"a","operator":"==","value":null}
                    """))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }
    }

    @Nested
    @DisplayName("parse(JsonNode)")
    class ParseJsonNode {

        @Test
        @DisplayName("null node → INVALID_DSL_SYNTAX")
        void nullNode() {
            assertThatThrownBy(() -> parser.parse((com.fasterxml.jackson.databind.JsonNode) null))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("NullNode → INVALID_DSL_SYNTAX")
        void jsonNullNode() {
            com.fasterxml.jackson.databind.JsonNode nullNode = com.fasterxml.jackson.databind.node.NullNode.instance;
            assertThatThrownBy(() -> parser.parse(nullNode))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("MissingNode → INVALID_DSL_SYNTAX")
        void missingNode() {
            com.fasterxml.jackson.databind.JsonNode missing = com.fasterxml.jackson.databind.node.MissingNode.getInstance();
            assertThatThrownBy(() -> parser.parse(missing))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("valid JsonNode → parses correctly")
        void validNode() throws Exception {
            com.fasterxml.jackson.databind.JsonNode node = new ObjectMapper()
                    .readTree("{\"attribute\":\"a\",\"operator\":\"==\",\"value\":\"1\"}");
            TargetingNode result = parser.parse(node);
            assertThat(result).isInstanceOf(ComparisonNode.class);
        }
    }
}
