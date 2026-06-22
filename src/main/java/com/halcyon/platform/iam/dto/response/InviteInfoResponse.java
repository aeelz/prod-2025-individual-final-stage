package com.halcyon.platform.iam.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.halcyon.platform.iam.domain.model.InviteToken;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Информация об invite-токене для Admin")
@JsonInclude(JsonInclude.Include.NON_NULL)
public record InviteInfoResponse(

                                 @Schema(description = "Уникальный идентификатор invite-токена",
                                         example = "550e8400-e29b-41d4-a716-446655440000") UUID id,

                                 @Schema(description = "Пользователь, которому выдан инвайт") UserResponse user,

                                 @Schema(description = "Текущий статус инвайта") InviteToken.Status status,

                                 @Schema(description = "ID Admin выдавшего инвайт", nullable = true) UUID issuedBy,

                                 @Schema(description = "ID Admin отозвавшего инвайт. Только при status=REVOKED",
                                         nullable = true) UUID revokedBy,

                                 @Schema(description = "Время отзыва. Только при status=REVOKED",
                                         nullable = true) Instant revokedAt,

                                 @Schema(description = "Время активации инвайта. Присутствует только при status=USED",
                                         example = "2024-01-16T09:00:00Z",
                                         nullable = true) Instant usedAt,

                                 @Schema(description = "Время истечения инвайта",
                                         example = "2024-01-17T10:30:00Z") Instant expiresAt,

                                 @Schema(description = "Время создания инвайта",
                                         example = "2024-01-15T10:30:00Z") Instant createdAt) {}
