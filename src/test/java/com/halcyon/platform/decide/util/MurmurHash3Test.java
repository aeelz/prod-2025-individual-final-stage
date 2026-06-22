package com.halcyon.platform.decide.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("MurmurHash3")
class MurmurHash3Test {

    @Nested
    @DisplayName("hash32")
    class Hash32 {

        @Test
        @DisplayName("deterministic — same input always produces same hash")
        void deterministic() {
            int h1 = MurmurHash3.hash32("test-input");
            int h2 = MurmurHash3.hash32("test-input");

            assertThat(h1).isEqualTo(h2);
        }

        @Test
        @DisplayName("different inputs produce different hashes")
        void differentInputs() {
            int h1 = MurmurHash3.hash32("input-a");
            int h2 = MurmurHash3.hash32("input-b");

            assertThat(h1).isNotEqualTo(h2);
        }

        @Test
        @DisplayName("empty string produces a hash")
        void emptyString() {
            int hash = MurmurHash3.hash32("");
            assertThat(hash).isEqualTo(MurmurHash3.hash32(""));
        }

        @Test
        @DisplayName("single character input")
        void singleChar() {
            int hash = MurmurHash3.hash32("a");
            assertThat(hash).isEqualTo(MurmurHash3.hash32("a"));
        }

        @Test
        @DisplayName("handles various string lengths (tail processing)")
        void variousLengths() {
            int h1 = MurmurHash3.hash32("a");
            int h2 = MurmurHash3.hash32("ab");
            int h3 = MurmurHash3.hash32("abc");
            int h4 = MurmurHash3.hash32("abcd");
            int h5 = MurmurHash3.hash32("abcde");

            assertThat(h1).isNotEqualTo(h2);
            assertThat(h2).isNotEqualTo(h3);
            assertThat(h3).isNotEqualTo(h4);
            assertThat(h4).isNotEqualTo(h5);
        }
    }

    @Nested
    @DisplayName("bucket")
    class Bucket {

        @Test
        @DisplayName("returns value in [0, 9999]")
        void rangeCheck() {
            for (int i = 0; i < 1000; i++) {
                int bucket = MurmurHash3.bucket("salt", "subject-" + i);
                assertThat(bucket).isBetween(0, 9999);
            }
        }

        @Test
        @DisplayName("deterministic for same salt+subject")
        void deterministic() {
            int b1 = MurmurHash3.bucket("salt", "user-123");
            int b2 = MurmurHash3.bucket("salt", "user-123");

            assertThat(b1).isEqualTo(b2);
        }

        @Test
        @DisplayName("different salts → likely different buckets")
        void differentSalts() {
            int b1 = MurmurHash3.bucket("salt-a", "user-1");
            int b2 = MurmurHash3.bucket("salt-b", "user-1");

            assertThat(b1).isNotEqualTo(b2);
        }

        @Test
        @DisplayName("different subjects → likely different buckets")
        void differentSubjects() {
            int b1 = MurmurHash3.bucket("salt", "user-1");
            int b2 = MurmurHash3.bucket("salt", "user-2");

            assertThat(b1).isNotEqualTo(b2);
        }
    }

    @Nested
    @DisplayName("percentage")
    class Percentage {

        @Test
        @DisplayName("returns value in [0.0, 1.0)")
        void rangeCheck() {
            for (int i = 0; i < 1000; i++) {
                double pct = MurmurHash3.percentage("salt", "subject-" + i);
                assertThat(pct).isGreaterThanOrEqualTo(0.0);
                assertThat(pct).isLessThan(1.0);
            }
        }

        @Test
        @DisplayName("deterministic for same salt+subject")
        void deterministic() {
            double p1 = MurmurHash3.percentage("salt", "user-42");
            double p2 = MurmurHash3.percentage("salt", "user-42");

            assertThat(p1).isEqualTo(p2);
        }

        @Test
        @DisplayName("percentage = bucket / 10000.0")
        void matchesBucket() {
            double pct = MurmurHash3.percentage("salt", "user-1");
            int bucket = MurmurHash3.bucket("salt", "user-1");

            assertThat(pct).isEqualTo(bucket / 10_000.0);
        }
    }
}
