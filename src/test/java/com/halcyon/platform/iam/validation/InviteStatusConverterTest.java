package com.halcyon.platform.iam.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.halcyon.platform.iam.domain.model.InviteToken;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InviteStatusConverter")
class InviteStatusConverterTest {

    private final InviteStatusConverter converter = new InviteStatusConverter();

    @Test
    @DisplayName("PENDING (uppercase) → Status.PENDING")
    void pending_upper() {
        assertThat(converter.convert("PENDING")).isEqualTo(InviteToken.Status.PENDING);
    }

    @Test
    @DisplayName("used (lowercase) → Status.USED")
    void used_lower() {
        assertThat(converter.convert("used")).isEqualTo(InviteToken.Status.USED);
    }

    @Test
    @DisplayName("Expired (mixed case) → Status.EXPIRED")
    void expired_mixed() {
        assertThat(converter.convert("Expired")).isEqualTo(InviteToken.Status.EXPIRED);
    }

    @Test
    @DisplayName("REVOKED → Status.REVOKED")
    void revoked() {
        assertThat(converter.convert("REVOKED")).isEqualTo(InviteToken.Status.REVOKED);
    }

    @Test
    @DisplayName("invalid value → throws IllegalArgumentException with descriptive message")
    void invalid_throwsWithMessage() {
        assertThatThrownBy(() -> converter.convert("INVALID"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid status 'INVALID'")
                .hasMessageContaining("PENDING");
    }
}
