package com.halcyon.platform.experiment.mapper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.experiment.domain.model.*;
import com.halcyon.platform.experiment.dto.request.GuardrailRequest;
import com.halcyon.platform.experiment.dto.request.MetricRequest;
import com.halcyon.platform.experiment.dto.request.VariantRequest;
import com.halcyon.platform.experiment.dto.response.ExperimentResponse;
import com.halcyon.platform.experiment.dto.response.GuardrailResponse;
import com.halcyon.platform.experiment.dto.response.MetricResponse;
import com.halcyon.platform.experiment.dto.response.ReviewResponse;
import com.halcyon.platform.experiment.dto.response.VariantResponse;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.flag.service.ValueTypeValidator;
import java.util.List;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface ExperimentMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "value", ignore = true)
    @Mapping(target = "key", source = "variantKey")
    @Mapping(target = "experiment", ignore = true)
    Variant toVariant(VariantRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "key", source = "metricKey")
    @Mapping(target = "experiment", ignore = true)
    ExperimentMetric toMetric(MetricRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "experiment", ignore = true)
    Guardrail toGuardrail(GuardrailRequest request);

    @Mapping(target = "flagKey", source = "experiment.featureFlag.key")
    @Mapping(target = "ownerId", source = "experiment.owner.id")
    @Mapping(target = "status", expression = "java(experiment.getStatus().name())")
    @Mapping(target = "conflictDomains", source = "experiment.conflictDomains")
    @Mapping(target = "priority", source = "experiment.priority")
    @Mapping(target = "bid", source = "experiment.bid")
    @Mapping(target = "outcome", expression = "java(experiment.getOutcome() != null ? experiment.getOutcome().name() : null)")
    @Mapping(target = "targetingRules", expression = "java(parseJson(experiment.getTargetingRules(), objectMapper))")
    ExperimentResponse toExperimentResponse(
                                            Experiment experiment,
                                            @Context FeatureFlag.ValueType flagValueType,
                                            @Context ValueTypeValidator validator,
                                            @Context ObjectMapper objectMapper);

    List<VariantResponse> toVariantResponseList(List<Variant> variants,
                                                @Context FeatureFlag.ValueType flagValueType,
                                                @Context ValueTypeValidator validator);

    @Mapping(target = "value", expression = "java(validator.deserialize(variant.getValue(), flagValueType))")
    @Mapping(target = "variantKey", source = "key")
    @Mapping(target = "isControl", expression = "java(variant.isControl())")
    VariantResponse toVariantResponse(
                                      Variant variant,
                                      @Context FeatureFlag.ValueType flagValueType,
                                      @Context ValueTypeValidator validator);

    @Mapping(target = "metricKey", source = "key")
    MetricResponse toMetricResponse(ExperimentMetric metric);

    @Mapping(target = "action", expression = "java(guardrail.getAction().name())")
    GuardrailResponse toGuardrailResponse(Guardrail guardrail);

    @Mapping(target = "reviewerId", source = "reviewer.id")
    @Mapping(target = "experimentVersion", source = "review.experimentVersion")
    @Mapping(target = "decision", expression = "java(review.getDecision().name())")
    ReviewResponse toReviewResponse(ExperimentReview review);

    default Object parseJson(String json, ObjectMapper objectMapper) {
        if (json == null || json.isBlank())
            return null;

        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            return json;
        }
    }
}
