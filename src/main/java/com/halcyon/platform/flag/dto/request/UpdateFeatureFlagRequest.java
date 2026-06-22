package com.halcyon.platform.flag.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Обновление значения по умолчанию feature flag")
public record UpdateFeatureFlagRequest(

                                       @Schema(
                                               description = "Новое значение. Тип должен соответствовать value_type флага",
                                               example = "true")
                                       @NotNull(message = "Default value is required") Object defaultValue) {}
