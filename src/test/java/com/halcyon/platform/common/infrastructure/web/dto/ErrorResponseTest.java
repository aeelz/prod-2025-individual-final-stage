package com.halcyon.platform.common.infrastructure.web.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ErrorResponse")
class ErrorResponseTest {

    @Test
    @DisplayName("of() → creates response without validation errors")
    void of() {
        ErrorResponse r = ErrorResponse.of("EXP_003", "Not found", 404, "/experiments/123");

        assertThat(r.code()).isEqualTo("EXP_003");
        assertThat(r.message()).isEqualTo("Not found");
        assertThat(r.status()).isEqualTo(404);
        assertThat(r.path()).isEqualTo("/experiments/123");
        assertThat(r.timestamp()).isNotNull();
        assertThat(r.validationErrors()).isNull();
    }

    @Test
    @DisplayName("ofValidation() → creates response with validation errors")
    void ofValidation() {
        var violation = new ErrorResponse.FieldViolation("email", "bad", "invalid email");
        ErrorResponse r = ErrorResponse.ofValidation("/users", List.of(violation));

        assertThat(r.code()).isEqualTo("VALIDATION_OO1");
        assertThat(r.message()).isEqualTo("Request validation failed");
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.path()).isEqualTo("/users");
        assertThat(r.validationErrors()).hasSize(1);
        assertThat(r.validationErrors().getFirst().field()).isEqualTo("email");
        assertThat(r.validationErrors().getFirst().rejectedValue()).isEqualTo("bad");
        assertThat(r.validationErrors().getFirst().message()).isEqualTo("invalid email");
    }
}
