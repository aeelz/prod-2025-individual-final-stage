package com.halcyon.platform.learning.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SimilarLearningResponse(

                                      UUID learningId,
                                      UUID experimentId,
                                      String experimentName,
                                      String flagKey,
                                      String result,
                                      String outcomeSummary,
                                      String mainMetricKey,
                                      Object tags,
                                      Object links,
                                      boolean hadGuardrailTriggers,
                                      String similarityReason,
                                      Instant completedAt) {}
