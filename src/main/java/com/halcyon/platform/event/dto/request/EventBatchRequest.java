package com.halcyon.platform.event.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.*;

@Schema(description = "Пакетный запрос на отправку событий")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventBatchRequest {

    @Schema(description = "Список событий (не может быть пустым)")
    @NotEmpty(message = "events must not be empty")
    @Valid
    private List<EventItem> events;

    @Schema(description = "Одно событие в пакете")
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class EventItem {

        @Schema(description = "Уникальный идентификатор события (для идемпотентности)", example = "a1b2c3d4-...")
        @NotNull(message = "eventId is required")
        private UUID eventId;

        @Schema(description = "Ключ типа события", example = "purchase")
        @NotBlank(message = "eventTypeKey is required")
        private String eventTypeKey;

        @Schema(description = "Идентификатор субъекта (пользователя / устройства)", example = "user-42")
        @NotBlank(message = "subjectId is required")
        private String subjectId;

        @Schema(description = "ID решения, к которому привязано событие (обязательно — события всегда относятся к конкретному decision)")
        @NotNull(message = "decisionId is required")
        private UUID decisionId;

        @Schema(description = "Произвольные свойства события")
        private Map<String, Object> properties;

        @Schema(description = "Время наступления события (ISO-8601)", example = "2025-01-01T12:00:00Z")
        @NotNull(message = "timestamp is required")
        private Instant timestamp;
    }
}
