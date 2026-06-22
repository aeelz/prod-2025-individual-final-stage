package com.halcyon.platform.iam.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InviteToken")
class InviteTokenTest {

    @Test
    @DisplayName("isUsed → true for USED status")
    void isUsed_true() {
        InviteToken token = InviteToken.builder()
                .status(InviteToken.Status.USED)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        assertThat(token.isUsed()).isTrue();
    }

    @Test
    @DisplayName("isUsed → false for PENDING status")
    void isUsed_false() {
        InviteToken token = InviteToken.builder()
                .status(InviteToken.Status.PENDING)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        assertThat(token.isUsed()).isFalse();
    }

    @Test
    @DisplayName("isRevoked → true for REVOKED status")
    void isRevoked_true() {
        InviteToken token = InviteToken.builder()
                .status(InviteToken.Status.REVOKED)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        assertThat(token.isRevoked()).isTrue();
    }

    @Test
    @DisplayName("isRevoked → false for PENDING status")
    void isRevoked_false() {
        InviteToken token = InviteToken.builder()
                .status(InviteToken.Status.PENDING)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        assertThat(token.isRevoked()).isFalse();
    }

    @Test
    @DisplayName("isExpired → true for PENDING token with past expiresAt")
    void isExpired_pendingPast() {
        InviteToken token = InviteToken.builder()
                .status(InviteToken.Status.PENDING)
                .expiresAt(Instant.now().minusSeconds(60))
                .build();
        assertThat(token.isExpired()).isTrue();
    }

    @Test
    @DisplayName("isExpired → false for PENDING token with future expiresAt")
    void isExpired_pendingFuture() {
        InviteToken token = InviteToken.builder()
                .status(InviteToken.Status.PENDING)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        assertThat(token.isExpired()).isFalse();
    }

    @Test
    @DisplayName("isExpired → false for USED token even with past expiresAt")
    void isExpired_used() {
        InviteToken token = InviteToken.builder()
                .status(InviteToken.Status.USED)
                .expiresAt(Instant.now().minusSeconds(60))
                .build();
        assertThat(token.isExpired()).isFalse();
    }

    @Test
    @DisplayName("isExpired → false for REVOKED token even with past expiresAt")
    void isExpired_revoked() {
        InviteToken token = InviteToken.builder()
                .status(InviteToken.Status.REVOKED)
                .expiresAt(Instant.now().minusSeconds(60))
                .build();
        assertThat(token.isExpired()).isFalse();
    }

    @Test
    @DisplayName("isPending → true for non-used, non-expired PENDING token")
    void isPending_true() {
        InviteToken token = InviteToken.builder()
                .status(InviteToken.Status.PENDING)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        assertThat(token.isPending()).isTrue();
    }

    @Test
    @DisplayName("isPending → false for USED token")
    void isPending_used() {
        InviteToken token = InviteToken.builder()
                .status(InviteToken.Status.USED)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        assertThat(token.isPending()).isFalse();
    }

    @Test
    @DisplayName("isPending → false for expired PENDING token")
    void isPending_expired() {
        InviteToken token = InviteToken.builder()
                .status(InviteToken.Status.PENDING)
                .expiresAt(Instant.now().minusSeconds(60))
                .build();
        assertThat(token.isPending()).isFalse();
    }

    @Test
    @DisplayName("isPending → true for REVOKED token (not used, not expired by definition)")
    void isPending_revoked() {
        InviteToken token = InviteToken.builder()
                .status(InviteToken.Status.REVOKED)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        assertThat(token.isPending()).isTrue();
    }
}
