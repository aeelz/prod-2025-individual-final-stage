package com.halcyon.platform.dsl.evaluator;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("ValueComparator")
class ValueComparatorTest {

    @Nested
    @DisplayName("compare — null handling")
    class CompareNull {

        @Test
        @DisplayName("both null → 0")
        void bothNull_returnsZero() {
            assertThat(ValueComparator.compare(null, null)).isZero();
        }

        @Test
        @DisplayName("actual null, expected non-null → negative")
        void actualNull_negative() {
            assertThat(ValueComparator.compare(null, "abc")).isNegative();
        }

        @Test
        @DisplayName("actual non-null, expected null → positive")
        void expectedNull_positive() {
            assertThat(ValueComparator.compare("abc", null)).isPositive();
        }
    }

    @Nested
    @DisplayName("compare — boolean")
    class CompareBoolean {

        @Test
        @DisplayName("true vs false → positive")
        void trueVsFalse() {
            assertThat(ValueComparator.compare("true", "false")).isPositive();
        }

        @Test
        @DisplayName("false vs true → negative")
        void falseVsTrue() {
            assertThat(ValueComparator.compare("false", "true")).isNegative();
        }

        @Test
        @DisplayName("TRUE vs FALSE (case-insensitive) → positive")
        void caseInsensitive() {
            assertThat(ValueComparator.compare("TRUE", "FALSE")).isPositive();
        }

        @Test
        @DisplayName("same booleans → 0")
        void sameBooleans() {
            assertThat(ValueComparator.compare("true", "true")).isZero();
            assertThat(ValueComparator.compare("false", "false")).isZero();
        }
    }

    @Nested
    @DisplayName("compare — numbers")
    class CompareNumbers {

        @Test
        @DisplayName("10 > 5 → positive")
        void greaterNumber() {
            assertThat(ValueComparator.compare("10", "5")).isPositive();
        }

        @Test
        @DisplayName("3 < 7 → negative")
        void lesserNumber() {
            assertThat(ValueComparator.compare("3", "7")).isNegative();
        }

        @Test
        @DisplayName("42 == 42 → zero")
        void equalNumbers() {
            assertThat(ValueComparator.compare("42", "42")).isZero();
        }

        @Test
        @DisplayName("42.0 == 42 → zero (BigDecimal)")
        void decimalEquality() {
            assertThat(ValueComparator.compare("42.0", "42")).isZero();
        }

        @Test
        @DisplayName("negative numbers: -5 < 3")
        void negativeNumbers() {
            assertThat(ValueComparator.compare("-5", "3")).isNegative();
        }

        @Test
        @DisplayName("decimal precision: 1.001 > 1.0")
        void decimalPrecision() {
            assertThat(ValueComparator.compare("1.001", "1.0")).isPositive();
        }
    }

    @Nested
    @DisplayName("compare — dates")
    class CompareDates {

        @Test
        @DisplayName("2025-06-01 > 2025-01-01")
        void laterDate() {
            assertThat(ValueComparator.compare("2025-06-01", "2025-01-01")).isPositive();
        }

        @Test
        @DisplayName("2024-01-01 < 2025-01-01")
        void earlierDate() {
            assertThat(ValueComparator.compare("2024-01-01", "2025-01-01")).isNegative();
        }

        @Test
        @DisplayName("same date → zero")
        void sameDate() {
            assertThat(ValueComparator.compare("2025-01-15", "2025-01-15")).isZero();
        }
    }

    @Nested
    @DisplayName("compare — semver")
    class CompareSemver {

        @Test
        @DisplayName("2.0.0 > 1.9.9")
        void majorGreater() {
            assertThat(ValueComparator.compare("2.0.0", "1.9.9")).isPositive();
        }

        @Test
        @DisplayName("1.6.0 > 1.5.9")
        void minorGreater() {
            assertThat(ValueComparator.compare("1.6.0", "1.5.9")).isPositive();
        }

        @Test
        @DisplayName("1.0.1 > 1.0.0")
        void patchGreater() {
            assertThat(ValueComparator.compare("1.0.1", "1.0.0")).isPositive();
        }

        @Test
        @DisplayName("same version → zero")
        void sameVersion() {
            assertThat(ValueComparator.compare("1.6.0", "1.6.0")).isZero();
        }

        @Test
        @DisplayName("different segment count: 1.6 vs 1.6.0 → zero (missing = 0)")
        void differentSegmentCount() {
            assertThat(ValueComparator.compare("1.6", "1.6.0")).isZero();
        }
    }

    @Nested
    @DisplayName("compare — string fallback")
    class CompareString {

        @Test
        @DisplayName("abc < xyz → negative (lexicographic)")
        void lexicographic() {
            assertThat(ValueComparator.compare("abc", "xyz")).isNegative();
        }

        @Test
        @DisplayName("same strings → zero")
        void sameStrings() {
            assertThat(ValueComparator.compare("hello", "hello")).isZero();
        }
    }

    @Nested
    @DisplayName("equals")
    class Equals {

        @Test
        @DisplayName("both null → true")
        void bothNull() {
            assertThat(ValueComparator.equals(null, null)).isTrue();
        }

        @Test
        @DisplayName("one null → false")
        void oneNull() {
            assertThat(ValueComparator.equals(null, "a")).isFalse();
            assertThat(ValueComparator.equals("a", null)).isFalse();
        }

        @Test
        @DisplayName("numeric equality: 42.0 == 42")
        void numericEquality() {
            assertThat(ValueComparator.equals("42.0", "42")).isTrue();
        }

        @Test
        @DisplayName("numeric inequality: 42 != 43")
        void numericInequality() {
            assertThat(ValueComparator.equals("42", "43")).isFalse();
        }

        @Test
        @DisplayName("boolean equality: TRUE == true")
        void booleanEquality() {
            assertThat(ValueComparator.equals("TRUE", "true")).isTrue();
        }

        @Test
        @DisplayName("boolean inequality: true != false")
        void booleanInequality() {
            assertThat(ValueComparator.equals("true", "false")).isFalse();
        }

        @Test
        @DisplayName("string equality")
        void stringEquality() {
            assertThat(ValueComparator.equals("hello", "hello")).isTrue();
            assertThat(ValueComparator.equals("hello", "world")).isFalse();
        }
    }
}
