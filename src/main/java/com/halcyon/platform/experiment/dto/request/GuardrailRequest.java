package com.halcyon.platform.experiment.dto.request;

import com.halcyon.platform.common.infrastructure.web.validation.ValidEnum;
import com.halcyon.platform.experiment.domain.model.Guardrail;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

@Schema(description = "Guardrail-метрика эксперимента — автоматическая защита при нарушении порога")
public record GuardrailRequest(

                               @Schema(description = "Ключ метрики, по которой выставляется guardrail",
                                       example = "error_rate")
                               @NotBlank(message = "Metric key is required") String metricKey,

                               @Schema(description = "Пороговое значение метрики", example = "0.05")
                               @NotNull(message = "Threshold is required") BigDecimal threshold,

                               @Schema(description = "Размер скользящего окна наблюдения (в секундах)", example = "3600")
                               @NotNull(message = "Window (seconds) is required")
                               @Positive(message = "Window must be positive") Integer windowSeconds,

                               @Schema(description = "Действие при нарушении порога",
                                       example = "PAUSE",
                                       allowableValues = {
                                               "PAUSE",
                                               "ROLLBACK" })
                               @NotBlank(message = "Action is required")
                               @ValidEnum(enumClass = Guardrail.Action.class) String action){

    public Guardrail.Action actionAsEnum() {
        return Guardrail.Action.valueOf(action);
    }
}
