package com.halcyon.platform.dsl.evaluator;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

public final class ValueComparator {

    private static final Pattern SEMVER_PATTERN = Pattern.compile("^\\d+(\\.\\d+)+$");
    private static final Pattern DATE_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    private ValueComparator() {}

    public static int compare(String actual, String expected) {
        if (actual == null || expected == null) {
            if (actual == null && expected == null)
                return 0;
            return actual == null
                    ? -1
                    : 1;
        }

        if (isBoolean(actual) && isBoolean(expected)) {
            return Boolean.compare(
                    Boolean.parseBoolean(actual),
                    Boolean.parseBoolean(expected));
        }

        BigDecimal numActual = tryParseNumber(actual);
        BigDecimal numExpected = tryParseNumber(expected);

        if (numActual != null && numExpected != null) {
            return numActual.compareTo(numExpected);
        }

        if (DATE_PATTERN.matcher(expected).matches() && DATE_PATTERN.matcher(actual).matches()) {
            LocalDate dateActual = tryParseDate(actual);
            LocalDate dateExpected = tryParseDate(expected);

            if (dateActual != null && dateExpected != null) {
                return dateActual.compareTo(dateExpected);
            }
        }

        if (SEMVER_PATTERN.matcher(expected).matches() && SEMVER_PATTERN.matcher(actual).matches()) {
            return compareSemver(actual, expected);
        }

        return actual.compareTo(expected);
    }

    private static boolean isBoolean(String value) {
        return "true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value);
    }

    private static BigDecimal tryParseNumber(String value) {
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static LocalDate tryParseDate(String value) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private static int compareSemver(String a, String b) {
        String[] partsA = a.split("\\.");
        String[] partsB = b.split("\\.");
        int maxLen = Math.max(partsA.length, partsB.length);

        for (int i = 0; i < maxLen; i++) {
            int segA = i < partsA.length
                    ? parseSegment(partsA[i])
                    : 0;
            int segB = i < partsB.length
                    ? parseSegment(partsB[i])
                    : 0;

            if (segA != segB) {
                return Integer.compare(segA, segB);
            }
        }

        return 0;
    }

    private static int parseSegment(String segment) {
        try {
            return Integer.parseInt(segment);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    public static boolean equals(String actual, String expected) {
        if (actual == null && expected == null)
            return true;
        if (actual == null || expected == null)
            return false;

        BigDecimal numActual = tryParseNumber(actual);
        BigDecimal numExpected = tryParseNumber(expected);

        if (numActual != null && numExpected != null) {
            return numActual.compareTo(numExpected) == 0;
        }

        if (isBoolean(actual) && isBoolean(expected)) {
            return Boolean.parseBoolean(actual) == Boolean.parseBoolean(expected);
        }

        return actual.equals(expected);
    }
}
