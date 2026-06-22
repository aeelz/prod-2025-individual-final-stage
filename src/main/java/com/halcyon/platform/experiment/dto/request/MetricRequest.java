package com.halcyon.platform.experiment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Метрика, привязанная к эксперименту")
public record MetricRequest(

                            @Schema(description = "Ключ метрики из справочника метрик", example = "revenue_per_user")
                            @NotBlank(message = "Metric key is required") String metricKey,

                            @Schema(description = "Является ли метрика первичной (основным критерием успеха)", example = "true")
                            @NotNull(message = "isPrimary flag is required") Boolean isPrimary) {}
