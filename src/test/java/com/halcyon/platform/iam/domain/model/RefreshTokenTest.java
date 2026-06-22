package com.halcyon.platform.iam.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("RefreshToken")
class RefreshTokenTest {

    @Test
    @DisplayName("isExpired → true when expiresAt is in the past")
    void isExpired_past() {
        RefreshToken token = RefreshToken.builder()
                .expiresAt(Instant.now().minusSeconds(60))
                .build();
        assertThat(token.isExpired()).isTrue();
    }

    @Test
    @DisplayName("isExpired → false when expiresAt is in the future")
    void isExpired_future() {
        RefreshToken token = RefreshToken.builder()
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        assertThat(token.isExpired()).isFalse();
    }

    @Test
    @DisplayName("isValid → true for non-revoked, non-expired token")
    void isValid_valid() {
        RefreshToken token = RefreshToken.builder()
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        assertThat(token.isValid()).isTrue();
    }

    @Test
    @DisplayName("isValid → false for revoked token")
    void isValid_revoked() {
        RefreshToken token = RefreshToken.builder()
                .expiresAt(Instant.now().plusSeconds(3600))
                .revoked(true)
                .build();
        assertThat(token.isValid()).isFalse();
    }

    @Test
    @DisplayName("isValid → false for expired, non-revoked token")
    void isValid_expired() {
        RefreshToken token = RefreshToken.builder()
                .expiresAt(Instant.now().minusSeconds(60))
                .build();
        assertThat(token.isValid()).isFalse();
    }

    @Test
    @DisplayName("isValid → false for revoked and expired token")
    void isValid_revokedAndExpired() {
        RefreshToken token = RefreshToken.builder()
                .expiresAt(Instant.now().minusSeconds(60))
                .revoked(true)
                .build();
        assertThat(token.isValid()).isFalse();
    }
}
