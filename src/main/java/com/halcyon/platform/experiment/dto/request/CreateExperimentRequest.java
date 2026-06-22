package com.halcyon.platform.experiment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Запрос на создание эксперимента")
public record CreateExperimentRequest(

                                      @Schema(description = "Ключ feature flag, к которому привязан эксперимент",
                                              example = "dark_mode_enabled")
                                      @NotBlank(message = "Flag key is required") String flagKey,

                                      @Schema(description = "Название эксперимента", example = "Тест тёмного режима")
                                      @NotBlank(message = "Experiment name is required")
                                      @Size(max = 500, message = "Name must not exceed 500 characters") String name,

                                      @Schema(description = "Описание цели эксперимента")
                                      @Size(max = 5000,
                                              message = "Description must not exceed 5000 characters") String description,

                                      @Schema(description = "Доля трафика (0.0001 = 0.01%, 1.0 = 100%)", example = "0.5")
                                      @NotNull(message = "Traffic percentage is required")
                                      @DecimalMin(value = "0.0001", message = "Traffic percentage must be at least 0.01%")
                                      @DecimalMax(value = "1.0",
                                              message = "Traffic percentage must not exceed 100%") BigDecimal trafficPercentage,

                                      @Schema(description = "Конфликтные домены (зоны продукта)") List<String> conflictDomains,

                                      @Schema(description = "Приоритет эксперимента (чем выше, тем больше шансов при конфликте)",
                                              example = "10")
                                      @Min(value = 0, message = "Priority must be at least 0") Integer priority,

                                      @Schema(description = "Ставка (bid) для разрешения конфликтов при равных приоритетах",
                                              example = "100.0")
                                      @DecimalMin(value = "0.0", message = "Bid must be non-negative") BigDecimal bid,

                                      @Schema(description = "Правила таргетинга в DSL-формате (произвольный объект)") Object targetingRules,

                                      @Schema(description = "Варианты эксперимента (минимум один)")
                                      @NotNull(message = "At least one variant is required")
                                      @Size(min = 1, message = "At least one variant is required")
                                      @Valid List<VariantRequest> variants,

                                      @Schema(description = "Метрики эксперимента")
                                      @Valid List<MetricRequest> metrics,

                                      @Schema(description = "Guardrail-метрики для автоматической защиты")
                                      @Valid List<GuardrailRequest> guardrails) {}
