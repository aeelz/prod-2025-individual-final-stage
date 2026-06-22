package com.halcyon.platform.iam.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Данные для обновления токенов")
public record RefreshRequest(

                             @Schema(description = "Действующий refresh-токен", example = "550e8400-e29b-41d4-a716-446655440000")
                             @NotBlank(message = "Refresh token is required") String refreshToken) {}
