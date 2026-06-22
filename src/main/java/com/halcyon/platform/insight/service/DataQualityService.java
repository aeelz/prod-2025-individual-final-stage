package com.halcyon.platform.insight.service;

import com.halcyon.platform.decide.domain.repository.DecisionRepository;
import com.halcyon.platform.event.domain.repository.EventAuditLogRepository;
import com.halcyon.platform.event.domain.repository.EventRepository;
import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.domain.model.Variant;
import com.halcyon.platform.experiment.service.ExperimentService;
import com.halcyon.platform.insight.dto.response.DataQualityResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class DataQualityService {

    private final EventAuditLogRepository auditLogRepository;
    private final EventRepository eventRepository;
    private final DecisionRepository decisionRepository;
    private final ExperimentService experimentService;

    @Transactional(readOnly = true)
    public DataQualityResponse getDataQuality(UUID experimentId) {
        Experiment experiment = experimentService.findById(experimentId);

        long total = auditLogRepository.countByExperimentId(experimentId);
        long accepted = auditLogRepository.countByExperimentIdAndOutcome(experimentId, "ACCEPTED");
        long rejected = auditLogRepository.countByExperimentIdAndOutcome(experimentId, "REJECTED");
        long duplicate = auditLogRepository.countByExperimentIdAndOutcome(experimentId, "DUPLICATE");

        BigDecimal rejectionRate = total > 0
                ? BigDecimal.valueOf(rejected).divide(BigDecimal.valueOf(total), 6, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        BigDecimal duplicateRate = total > 0
                ? BigDecimal.valueOf(duplicate).divide(BigDecimal.valueOf(total), 6, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        BigDecimal attributionCompleteness = computeAttributionCompleteness(experimentId);
        BigDecimal avgLatency = eventRepository.avgDeliveryLatencyMs(experimentId);
        BigDecimal p95Latency = eventRepository.p95DeliveryLatencyMs(experimentId);
        List<DataQualityResponse.ReasonCount> topReasons = buildTopReasons(experimentId);
        List<DataQualityResponse.VariantSkew> trafficSkew = buildTrafficSkew(experiment);

        return DataQualityResponse.builder()
                .totalEvents(total)
                .acceptedEvents(accepted)
                .rejectedEvents(rejected)
                .duplicateEvents(duplicate)
                .rejectionRate(rejectionRate)
                .duplicateRate(duplicateRate)
                .attributionCompleteness(attributionCompleteness)
                .avgDeliveryLatencyMs(avgLatency)
                .p95DeliveryLatencyMs(p95Latency)
                .topRejectionReasons(topReasons)
                .trafficSkew(trafficSkew)
                .build();
    }

    private BigDecimal computeAttributionCompleteness(UUID experimentId) {
        long totalEvents = eventRepository.countByExperimentId(experimentId);
        if (totalEvents == 0) {
            return BigDecimal.ZERO;
        }
        long confirmed = eventRepository.countByExperimentIdAndExposureConfirmed(experimentId, true);
        return BigDecimal.valueOf(confirmed)
                .divide(BigDecimal.valueOf(totalEvents), 6, RoundingMode.HALF_UP);
    }

    private List<DataQualityResponse.ReasonCount> buildTopReasons(UUID experimentId) {
        List<Object[]> rows = auditLogRepository.findTopRejectionReasons(experimentId, 5);
        List<DataQualityResponse.ReasonCount> reasons = new ArrayList<>();
        for (Object[] row : rows) {
            reasons.add(DataQualityResponse.ReasonCount.builder()
                    .reason((String) row[0])
                    .count(((Number) row[1]).longValue())
                    .build());
        }
        return reasons;
    }

    private List<DataQualityResponse.VariantSkew> buildTrafficSkew(Experiment experiment) {
        long totalDecisions = decisionRepository.countByExperimentId(experiment.getId());
        List<DataQualityResponse.VariantSkew> skewList = new ArrayList<>();

        for (Variant variant : experiment.getVariants()) {
            long variantDecisions = decisionRepository.countByExperimentIdAndVariantId(
                    experiment.getId(), variant.getId());

            BigDecimal expectedPercent = variant.getWeight().multiply(BigDecimal.valueOf(100))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal actualPercent = totalDecisions > 0
                    ? BigDecimal.valueOf(variantDecisions)
                            .multiply(BigDecimal.valueOf(100))
                            .divide(BigDecimal.valueOf(totalDecisions), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            BigDecimal skew = actualPercent.subtract(expectedPercent).abs();

            skewList.add(DataQualityResponse.VariantSkew.builder()
                    .variantId(variant.getId())
                    .variantKey(variant.getKey())
                    .isControl(variant.isControl())
                    .expectedPercent(expectedPercent)
                    .actualPercent(actualPercent)
                    .skewPercent(skew)
                    .build());
        }
        return skewList;
    }
}
