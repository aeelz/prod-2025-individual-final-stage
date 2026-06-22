package com.halcyon.platform.experiment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

@Schema(description = "Вариант эксперимента")
public record VariantRequest(

                             @Schema(description = "Уникальный ключ варианта внутри эксперимента", example = "control")
                             @NotBlank(message = "Variant key is required") String variantKey,

                             @Schema(description = "Значение варианта (тип должен соответствовать value_type флага)")
                             @NotNull(message = "Variant value is required") Object value,

                             @Schema(description = "Относительный вес варианта (используется для распределения трафика)",
                                     example = "0.5")
                             @NotNull(message = "Weight is required")
                             @Positive(message = "Weight must be positive") BigDecimal weight,

                             @Schema(description = "Является ли вариант контрольной группой", example = "false")
                             @NotNull(message = "isControl flag is required") Boolean isControl) {}
