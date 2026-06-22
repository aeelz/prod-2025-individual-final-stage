package com.halcyon.platform.iam.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Пара токенов доступа")
public record TokenResponse(

                            @Schema(description = "JWT access-токен", example = "eyJhbGciOiJIUzI1NiJ9...") String accessToken,

                            @Schema(description = "Refresh-токен для обновления access-токена",
                                    example = "550e8400-e29b-41d4-a716-446655440000") String refreshToken) {}
