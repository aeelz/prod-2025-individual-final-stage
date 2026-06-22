package com.halcyon.platform.common.infrastructure.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@Schema(description = "Статус здоровья приложения")
public class HealthResponse {

    @Schema(description = "Общий статус (UP, DOWN, OUT_OF_SERVICE)", example = "UP")
    private String status;

    @Schema(description = "Имя приложения", example = "lotty-platform")
    private String app;

    @Schema(description = "Время проверки", example = "2023-10-15T10:00:00Z")
    private Instant timestamp;

    @Schema(description = "Детали по компонентам (только для /ready)", nullable = true)
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private Map<String, ComponentDetail> components;

    @Data
    @Builder
    @Schema(description = "Детали здоровья конкретного компонента")
    public static class ComponentDetail {

        @Schema(description = "Статус компонента", example = "UP")
        private String status;

        @Schema(description = "Технические детали (версия, тип базы и т.д.)")
        @JsonInclude(JsonInclude.Include.NON_EMPTY)
        private Map<String, Object> details;
    }
}
