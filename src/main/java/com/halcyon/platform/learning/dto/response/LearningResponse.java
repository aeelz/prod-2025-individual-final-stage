package com.halcyon.platform.learning.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LearningResponse(

                               UUID id,
                               UUID experimentId,
                               String flagKey,
                               String experimentName,
                               String hypothesis,
                               String mainMetricKey,
                               Object guardrailsSummary,
                               String result,
                               String outcomeSummary,
                               Object tags,
                               Object links,
                               String notes,
                               Boolean isComplete,
                               UUID createdById,
                               UUID updatedById,
                               Instant createdAt,
                               Instant updatedAt) {}
