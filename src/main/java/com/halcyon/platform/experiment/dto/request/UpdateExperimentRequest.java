package com.halcyon.platform.experiment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Частичное обновление эксперимента (все поля опциональны, передаются только изменяемые)")
public record UpdateExperimentRequest(

                                      @Schema(description = "Новое название")
                                      @Size(max = 500, message = "Name must not exceed 500 characters") String name,

                                      @Schema(description = "Новое описание")
                                      @Size(max = 5000,
                                              message = "Description must not exceed 5000 characters") String description,

                                      @Schema(description = "Новая доля трафика (0.0001–1.0)")
                                      @DecimalMin(value = "0.0001", message = "Traffic percentage must be at least 0.01%")
                                      @DecimalMax(value = "1.0",
                                              message = "Traffic percentage must not exceed 100%") BigDecimal trafficPercentage,

                                      @Schema(description = "Новый список конфликтных доменов") List<String> conflictDomains,

                                      @Schema(description = "Новый приоритет")
                                      @Min(value = 0, message = "Priority must be at least 0") Integer priority,

                                      @Schema(description = "Новая ставка (bid)")
                                      @DecimalMin(value = "0.0", message = "Bid must be non-negative") BigDecimal bid,

                                      @Schema(description = "Новые правила таргетинга (заменяют текущие полностью)") Object targetingRules,

                                      @Schema(description = "Новый список вариантов (заменяет текущий полностью)")
                                      @Size(min = 1, message = "At least one variant is required")
                                      @Valid List<VariantRequest> variants,

                                      @Schema(description = "Новый список метрик (заменяет текущий полностью)")
                                      @Valid List<MetricRequest> metrics,

                                      @Schema(description = "Новый список guardrails (заменяет текущий полностью)")
                                      @Valid List<GuardrailRequest> guardrails) {}
