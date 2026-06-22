package com.halcyon.platform.experiment.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.Builder;

@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ExperimentResponse(

                                 UUID id,
                                 String flagKey,
                                 String name,
                                 String description,
                                 String status,
                                 Integer version,
                                 BigDecimal trafficPercentage,
                                 List<String> conflictDomains,
                                 Integer priority,
                                 BigDecimal bid,
                                 Object targetingRules,
                                 String outcome,
                                 String outcomeComment,
                                 UUID winnerVariantId,
                                 UUID ownerId,
                                 Instant createdAt,
                                 Instant updatedAt,
                                 Instant startedAt,
                                 Instant completedAt,
                                 List<VariantResponse> variants,
                                 List<MetricResponse> metrics,
                                 List<GuardrailResponse> guardrails,
                                 List<ReviewResponse> reviews) {}
