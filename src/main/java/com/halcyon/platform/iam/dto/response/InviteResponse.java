package com.halcyon.platform.iam.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Результат создания invite-токена.")
public record InviteResponse(

                             @Schema(description = "ID созданного пользователя",
                                     example = "550e8400-e29b-41d4-a716-446655440000") UUID userId,

                             @Schema(description = "Сырой invite-токен для передачи пользователю. Показывается один раз",
                                     example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890") String inviteToken,

                             @Schema(description = "Напоминание о необходимости сохранить токен",
                                     example = "Save this token — it will not be shown again") String note) {}
