package com.halcyon.platform.dsl.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.dsl.evaluator.TargetingEvaluator;
import com.halcyon.platform.dsl.model.ComparisonNode;
import com.halcyon.platform.dsl.model.ComparisonOperator;
import com.halcyon.platform.dsl.model.TargetingNode;
import com.halcyon.platform.dsl.parser.TargetingParser;
import com.halcyon.platform.dsl.parser.TargetingValidator;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("TargetingEngine")
class TargetingEngineTest {

    private TargetingParser parser;
    private TargetingEvaluator evaluator;
    private TargetingValidator validator;
    private TargetingEngine engine;

    @BeforeEach
    void setUp() {
        parser = mock(TargetingParser.class);
        evaluator = mock(TargetingEvaluator.class);
        validator = mock(TargetingValidator.class);
        engine = new TargetingEngine(parser, evaluator, validator);
    }

    @Nested
    @DisplayName("evaluate")
    class Evaluate {

        @Test
        @DisplayName("null rules → true (no targeting)")
        void nullRules_returnsTrue() {
            assertThat(engine.evaluate(null, Map.of("a", "b"))).isTrue();
            verifyNoInteractions(parser);
        }

        @Test
        @DisplayName("blank rules → true")
        void blankRules_returnsTrue() {
            assertThat(engine.evaluate("  ", Map.of("a", "b"))).isTrue();
        }

        @Test
        @DisplayName("null attributes → false")
        void nullAttributes_returnsFalse() {
            assertThat(engine.evaluate("{}", null)).isFalse();
        }

        @Test
        @DisplayName("empty attributes → false")
        void emptyAttributes_returnsFalse() {
            assertThat(engine.evaluate("{}", Map.of())).isFalse();
        }

        @Test
        @DisplayName("parser exception → false (graceful degradation)")
        void parserException_returnsFalse() {
            when(parser.parse(anyString())).thenThrow(new RuntimeException("parse error"));
            assertThat(engine.evaluate("{invalid}", Map.of("a", "b"))).isFalse();
        }

        @Test
        @DisplayName("valid rules, evaluator returns true → true")
        void validRules_evaluatorTrue() {
            TargetingNode node = new ComparisonNode("country", ComparisonOperator.EQUALS, "RU");
            when(parser.parse(anyString())).thenReturn(node);
            when(evaluator.evaluate(eq(node), any())).thenReturn(true);

            assertThat(engine.evaluate("{}", Map.of("country", "RU"))).isTrue();
        }

        @Test
        @DisplayName("valid rules, evaluator returns false → false")
        void validRules_evaluatorFalse() {
            TargetingNode node = new ComparisonNode("country", ComparisonOperator.EQUALS, "RU");
            when(parser.parse(anyString())).thenReturn(node);
            when(evaluator.evaluate(eq(node), any())).thenReturn(false);

            assertThat(engine.evaluate("{}", Map.of("country", "US"))).isFalse();
        }
    }

    @Nested
    @DisplayName("validateRules")
    class ValidateRules {

        @Test
        @DisplayName("null rules → no exception")
        void nullRules_noException() {
            engine.validateRules(null);
            verifyNoInteractions(parser);
        }

        @Test
        @DisplayName("blank rules → no exception")
        void blankRules_noException() {
            engine.validateRules("  ");
            verifyNoInteractions(parser);
        }

        @Test
        @DisplayName("valid rules → parses and validates")
        void validRules_parsesAndValidates() {
            TargetingNode node = new ComparisonNode("a", ComparisonOperator.EQUALS, "b");
            when(parser.parse(anyString())).thenReturn(node);

            engine.validateRules("{}");

            verify(parser).parse(anyString());
            verify(validator).validateOrThrow(node);
        }

        @Test
        @DisplayName("invalid rules → exception propagates")
        void invalidRules_throwsPropagated() {
            when(parser.parse(anyString())).thenThrow(new BusinessException(ErrorCode.INVALID_DSL_SYNTAX, "bad"));

            assertThatThrownBy(() -> engine.validateRules("{}"))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }
    }

    @Nested
    @DisplayName("parse")
    class Parse {

        @Test
        @DisplayName("delegates to parser")
        void delegatesToParser() {
            TargetingNode node = new ComparisonNode("a", ComparisonOperator.EQUALS, "b");
            when(parser.parse(anyString())).thenReturn(node);

            TargetingNode result = engine.parse("{}");

            assertThat(result).isEqualTo(node);
            verify(parser).parse("{}");
        }
    }
}
