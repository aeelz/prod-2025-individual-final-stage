package com.halcyon.platform.metric.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Частичное обновление определения метрики (все поля опциональны)")
public record UpdateMetricRequest(

                                  @Schema(description = "Новое название метрики")
                                  @Size(max = 500, message = "name must not exceed 500 characters") String name,

                                  @Schema(description = "Новое описание метрики")
                                  @Size(max = 5000, message = "description must not exceed 5000 characters") String description,

                                  @Schema(description = "Конфигурация агрегации (произвольный объект)") Object aggregation,

                                  @Schema(description = "Требует ли метрика предшествующего exposure") Boolean requiresExposure) {}
