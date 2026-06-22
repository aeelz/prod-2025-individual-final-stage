package com.halcyon.platform.iam.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.halcyon.platform.iam.domain.model.InviteToken;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "История invite-токенов пользователя")
public record InviteHistoryResponse(

                                    @Schema(description = "Пользователь, которому принадлежит история") UserResponse user,

                                    @Schema(description = "Общее количество инвайтов в истории", example = "3") int totalCount,

                                    @Schema(description = "Записи истории") List<Entry> entries) {

    @Schema(description = "Запись в истории инвайтов")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Entry(

                        @Schema(description = "ID invite-токена") UUID id,

                        @Schema(description = "Статус токена") InviteToken.Status status,

                        @Schema(description = "ID Admin выдавшего инвайт", nullable = true) UUID issuedBy,

                        @Schema(description = "ID Admin отозвавшего инвайт. Только при status=REVOKED",
                                nullable = true) UUID revokedBy,

                        @Schema(description = "Время отзыва. Только при status=REVOKED", nullable = true) Instant revokedAt,

                        @Schema(description = "Время активации. Только при status=USED", nullable = true) Instant usedAt,

                        @Schema(description = "Время истечения токена", example = "2024-01-17T10:30:00Z") Instant expiresAt,

                        @Schema(description = "Время создания токена", example = "2024-01-15T10:30:00Z") Instant createdAt) {}
}
