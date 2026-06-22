package com.halcyon.platform.experiment.service;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.experiment.domain.model.Variant;
import com.halcyon.platform.experiment.dto.request.GuardrailRequest;
import com.halcyon.platform.experiment.dto.request.MetricRequest;
import com.halcyon.platform.experiment.dto.request.VariantRequest;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.flag.service.ValueTypeValidator;
import com.halcyon.platform.metric.domain.repository.MetricDefinitionRepository;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ExperimentValidationService {

    private final ValueTypeValidator valueTypeValidator;
    private final MetricDefinitionRepository metricRepository;

    public void validateVariants(
                                 List<VariantRequest> variants,
                                 BigDecimal trafficPercentage,
                                 FeatureFlag.ValueType flagValueType) {
        if (variants == null || variants.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_VARIANTS, "At least one variant is required");
        }

        validateUniqueVariants(variants);
        validateOneControlVariant(variants);
        validateVariantsControlWeight(variants, trafficPercentage);
        validateVariantValues(variants, flagValueType);
    }

    private void validateUniqueVariants(List<VariantRequest> variants) {
        long distinctKeys = variants.stream().map(VariantRequest::variantKey).distinct().count();
        if (distinctKeys != variants.size()) {
            throw new BusinessException(ErrorCode.INVALID_VARIANTS, "Variant keys must be unique within an experiment");
        }
    }

    private void validateOneControlVariant(List<VariantRequest> variants) {
        long controlCount = variants.stream().filter(v -> Boolean.TRUE.equals(v.isControl())).count();
        if (controlCount != 1) {
            throw new BusinessException(ErrorCode.INVALID_VARIANTS,
                    "Exactly one variant must be marked as control, found: " + controlCount);
        }
    }

    private void validateVariantsControlWeight(List<VariantRequest> variants, BigDecimal trafficPercentage) {
        BigDecimal totalWeight = variants.stream().map(VariantRequest::weight)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (totalWeight.compareTo(trafficPercentage) != 0) {
            throw new BusinessException(
                    ErrorCode.INVALID_VARIANTS,
                    "Sum of variant weights (%s) must equal traffic percentage (%s)"
                            .formatted(totalWeight.toPlainString(), trafficPercentage.toPlainString()));
        }
    }

    private void validateVariantValues(List<VariantRequest> variants, FeatureFlag.ValueType flagValueType) {
        for (VariantRequest request : variants) {
            try {
                valueTypeValidator.validateAndSerialize(request.value(), flagValueType);
            } catch (BusinessException e) {
                throw new BusinessException(
                        ErrorCode.INVALID_VARIANTS,
                        "Variant '%s' value is invalid: %s"
                                .formatted(request.variantKey(), e.getMessage()));
            }
        }
    }

    public void validateMetrics(List<MetricRequest> metrics) {
        if (metrics == null || metrics.isEmpty()) {
            return; // empty metrics allowed in DRAFT; enforced at submitForReview
        }

        long primaryCount = metrics.stream().filter(m -> Boolean.TRUE.equals(m.isPrimary())).count();
        if (primaryCount > 1) {
            throw new BusinessException(
                    ErrorCode.INVALID_METRICS,
                    "At most one primary metric is allowed, found: " + primaryCount);
        }

        long distinctKeys = metrics.stream().map(MetricRequest::metricKey).distinct().count();
        if (distinctKeys != metrics.size()) {
            throw new BusinessException(
                    ErrorCode.INVALID_METRICS,
                    "Metric keys must be unique within an experiment");
        }

        for (MetricRequest metric : metrics) {
            if (!metricRepository.existsByMetricKey(metric.metricKey())) {
                throw new BusinessException(
                        ErrorCode.METRIC_NOT_FOUND,
                        "Metric with key '%s' not found in catalog".formatted(metric.metricKey()));
            }
        }
    }

    public void validateVariantWeightSum(List<Variant> variants, BigDecimal trafficPercentage) {
        BigDecimal totalWeight = variants.stream()
                .map(Variant::getWeight)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (totalWeight.compareTo(trafficPercentage) != 0) {
            throw new BusinessException(
                    ErrorCode.INVALID_VARIANTS,
                    "Sum of variant weights (%s) must equal traffic percentage (%s)"
                            .formatted(totalWeight.toPlainString(), trafficPercentage.toPlainString()));
        }
    }

    public void validateGuardrails(List<GuardrailRequest> guardrails) {
        if (guardrails == null || guardrails.isEmpty()) {
            return;
        }

        for (GuardrailRequest gr : guardrails) {
            if (!metricRepository.existsByMetricKey(gr.metricKey())) {
                throw new BusinessException(
                        ErrorCode.METRIC_NOT_FOUND,
                        "Guardrail metric with key '%s' not found in catalog".formatted(gr.metricKey()));
            }
        }
    }
}
