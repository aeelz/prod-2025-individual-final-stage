package com.halcyon.platform.dsl.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("ComparisonOperator")
class ComparisonOperatorTest {

    @Nested
    @DisplayName("parse")
    class ParseTests {

        @ParameterizedTest
        @CsvSource({
                "==, EQUALS",
                "!=, NOT_EQUALS",
                "IN, IN",
                "NOT_IN, NOT_IN",
                "NOT IN, NOT_IN",
                ">, GREATER_THAN",
                ">=, GREATER_THAN_OR_EQUAL",
                "<, LESS_THAN",
                "<=, LESS_THAN_OR_EQUAL"
        })
        @DisplayName("парсит все допустимые операторы")
        void parsesAllOperators(String input, String expected) {
            assertThat(ComparisonOperator.parse(input)).isEqualTo(ComparisonOperator.valueOf(expected));
        }

        @Test
        @DisplayName("неизвестный оператор → INVALID_DSL_SYNTAX")
        void unknownOperator() {
            assertThatThrownBy(() -> ComparisonOperator.parse("LIKE"))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }
    }

    @Nested
    @DisplayName("isCollectionOperator")
    class CollectionOperator {

        @Test
        @DisplayName("IN и NOT_IN — коллекционные")
        void collectionOperators() {
            assertThat(ComparisonOperator.IN.isCollectionOperator()).isTrue();
            assertThat(ComparisonOperator.NOT_IN.isCollectionOperator()).isTrue();
        }

        @Test
        @DisplayName("остальные — не коллекционные")
        void nonCollectionOperators() {
            assertThat(ComparisonOperator.EQUALS.isCollectionOperator()).isFalse();
            assertThat(ComparisonOperator.GREATER_THAN.isCollectionOperator()).isFalse();
        }
    }

    @Nested
    @DisplayName("isOrderingOperator")
    class OrderingOperator {

        @Test
        @DisplayName(">, >=, <, <= — ordering")
        void orderingOperators() {
            assertThat(ComparisonOperator.GREATER_THAN.isOrderingOperator()).isTrue();
            assertThat(ComparisonOperator.GREATER_THAN_OR_EQUAL.isOrderingOperator()).isTrue();
            assertThat(ComparisonOperator.LESS_THAN.isOrderingOperator()).isTrue();
            assertThat(ComparisonOperator.LESS_THAN_OR_EQUAL.isOrderingOperator()).isTrue();
        }

        @Test
        @DisplayName("==, != — не ordering")
        void nonOrderingOperators() {
            assertThat(ComparisonOperator.EQUALS.isOrderingOperator()).isFalse();
            assertThat(ComparisonOperator.NOT_EQUALS.isOrderingOperator()).isFalse();
        }
    }

    @Nested
    @DisplayName("symbol")
    class Symbol {

        @Test
        @DisplayName("каждый оператор имеет символ")
        void everyOperatorHasSymbol() {
            for (ComparisonOperator op : ComparisonOperator.values()) {
                assertThat(op.symbol()).isNotNull().isNotBlank();
            }
        }
    }
}
