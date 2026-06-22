package com.halcyon.platform.iam.dto.response;

import com.halcyon.platform.iam.domain.model.User;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Данные пользователя")
public record UserResponse(

                           @Schema(description = "Уникальный идентификатор",
                                   example = "550e8400-e29b-41d4-a716-446655440000") UUID id,

                           @Schema(description = "ФИО сотрудника", example = "Иванов Иван Иванович") String fullName,

                           @Schema(description = "Email", example = "ivanov@lotty.internal") String email,

                           @Schema(description = "Роль пользователя в системе") User.Role role,

                           @Schema(description = "Активен ли аккаунт. FALSE до активации по invite-токену",
                                   example = "true") boolean active,

                           @Schema(description = "Дата и время создания аккаунта",
                                   example = "2024-01-15T10:30:00Z") Instant createdAt) {}
