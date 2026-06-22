package com.halcyon.platform.iam.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("HashUtil")
class HashUtilTest {

    @Test
    @DisplayName("sha256 - known input produces correct hex hash")
    void knownInput() {
        String hash = HashUtil.sha256("hello");
        assertThat(hash).isEqualTo("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824");
    }

    @Test
    @DisplayName("sha256 - same input always produces same hash (deterministic)")
    void deterministic() {
        String raw = "test-token-abc-123";
        assertThat(HashUtil.sha256(raw)).isEqualTo(HashUtil.sha256(raw));
    }

    @Test
    @DisplayName("sha256 - different inputs produce different hashes")
    void differentInputs() {
        assertThat(HashUtil.sha256("abc")).isNotEqualTo(HashUtil.sha256("def"));
    }

    @Test
    @DisplayName("sha256 - returns 64-character lowercase hex string")
    void returns64HexChars() {
        String hash = HashUtil.sha256("any input");
        assertThat(hash).hasSize(64).matches("[0-9a-f]+");
    }

    @Test
    @DisplayName("sha256 - empty string produces known hash")
    void emptyString() {
        String hash = HashUtil.sha256("");
        assertThat(hash).isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    }
}
