package com.halcyon.platform.metric.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Запрос на создание определения метрики")
public record CreateMetricRequest(

                                  @Schema(description = "Уникальный ключ метрики (строчные буквы, цифры, подчёркивание)",
                                          example = "revenue_per_user")
                                  @NotBlank(message = "Metric key is required")
                                  @Size(max = 255, message = "metricKey must not exceed 255 characters") String metricKey,

                                  @Schema(description = "Человекочитаемое название метрики", example = "Выручка на пользователя")
                                  @NotBlank(message = "Name is required")
                                  @Size(max = 500, message = "name must not exceed 500 characters") String name,

                                  @Schema(description = "Описание метрики")
                                  @Size(max = 5000, message = "description must not exceed 5000 characters") String description,

                                  @Schema(description = "Конфигурация агрегации (произвольный объект)")
                                  @NotNull(message = "aggregation is required") Object aggregation,

                                  @Schema(description = "Требует ли метрика предшествующего exposure", example = "true")
                                  @NotNull(message = "requiresExposure is required") Boolean requiresExposure) {}
