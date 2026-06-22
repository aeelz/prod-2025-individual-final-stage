package com.halcyon.platform.experiment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Запись о срабатывании guardrail")
public record GuardrailTriggerResponse(

                                       @Schema(description = "Идентификатор записи") UUID id,

                                       @Schema(description = "Идентификатор эксперимента") UUID experimentId,

                                       @Schema(description = "Идентификатор guardrail, сработавшего триггера") UUID guardrailId,

                                       @Schema(description = "Ключ метрики") String metricKey,

                                       @Schema(description = "Пороговое значение метрики") BigDecimal threshold,

                                       @Schema(description = "Окно наблюдения (в секундах)") Integer windowSeconds,

                                       @Schema(description = "Фактическое значение метрики в момент срабатывания") BigDecimal actualValue,

                                       @Schema(description = "Действие, выполненное при срабатывании: PAUSE или ROLLBACK") String action,

                                       @Schema(description = "Время срабатывания") Instant triggeredAt) {}
