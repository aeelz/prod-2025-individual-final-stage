package com.halcyon.platform.insight.service;

import com.halcyon.platform.event.domain.repository.EventRepository;
import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.domain.model.ExperimentMetric;
import com.halcyon.platform.experiment.domain.model.Variant;
import com.halcyon.platform.experiment.service.ExperimentService;
import com.halcyon.platform.insight.dto.response.SegmentedReportResponse;
import com.halcyon.platform.metric.domain.model.MetricDefinition;
import com.halcyon.platform.metric.domain.repository.MetricDefinitionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class SegmentationService {

    private final EventRepository eventRepository;
    private final ExperimentService experimentService;
    private final MetricDefinitionRepository metricDefinitionRepository;

    @Transactional(readOnly = true)
    public List<String> getAvailableKeys(UUID experimentId) {
        experimentService.findById(experimentId);
        return eventRepository.findDistinctPropertyKeys(experimentId);
    }

    @Transactional(readOnly = true)
    public SegmentedReportResponse getSegmentedReport(UUID experimentId, String segmentKey, Instant from, Instant to) {
        Experiment experiment = experimentService.findById(experimentId);

        Instant reportFrom = resolveFrom(from, experiment);
        Instant reportTo = to != null
                ? to
                : Instant.now();

        List<Object[]> rows = eventRepository.countBySegment(experimentId, segmentKey, reportFrom, reportTo);
        Map<String, Map<UUID, Map<String, Long>>> segmentData = groupBySegment(rows);

        List<SegmentedReportResponse.Segment> segments = buildSegments(experiment, segmentData);

        return SegmentedReportResponse.builder()
                .experimentId(experimentId)
                .segmentKey(segmentKey)
                .segments(segments)
                .build();
    }

    private Instant resolveFrom(Instant from, Experiment experiment) {
        if (from != null) {
            return from;
        }
        return experiment.getStartedAt() != null
                ? experiment.getStartedAt()
                : experiment.getCreatedAt();
    }

    private Map<String, Map<UUID, Map<String, Long>>> groupBySegment(List<Object[]> rows) {
        Map<String, Map<UUID, Map<String, Long>>> segmentData = new LinkedHashMap<>();
        for (Object[] row : rows) {
            String segmentValue = (String) row[0];
            UUID variantId = (UUID) row[1];
            String eventType = (String) row[2];
            long count = ((Number) row[3]).longValue();

            segmentData
                    .computeIfAbsent(segmentValue, k -> new LinkedHashMap<>())
                    .computeIfAbsent(variantId, k -> new LinkedHashMap<>())
                    .put(eventType, count);
        }
        return segmentData;
    }

    private List<SegmentedReportResponse.Segment> buildSegments(
                                                                Experiment experiment,
                                                                Map<String, Map<UUID, Map<String, Long>>> segmentData) {
        List<SegmentedReportResponse.Segment> segments = new ArrayList<>();
        for (Map.Entry<String, Map<UUID, Map<String, Long>>> entry : segmentData.entrySet()) {
            List<SegmentedReportResponse.VariantMetrics> variantMetrics = buildVariantMetrics(experiment, entry.getValue());
            segments.add(SegmentedReportResponse.Segment.builder()
                    .segmentValue(entry.getKey())
                    .variants(variantMetrics)
                    .build());
        }
        return segments;
    }

    private List<SegmentedReportResponse.VariantMetrics> buildVariantMetrics(
                                                                             Experiment experiment,
                                                                             Map<UUID, Map<String, Long>> variantCounts) {
        List<SegmentedReportResponse.VariantMetrics> result = new ArrayList<>();
        for (Variant variant : experiment.getVariants()) {
            Map<String, Long> eventCounts = variantCounts.getOrDefault(variant.getId(), Collections.emptyMap());
            Map<String, BigDecimal> metrics = computeMetricsFromCounts(experiment.getMetrics(), eventCounts);

            result.add(SegmentedReportResponse.VariantMetrics.builder()
                    .variantId(variant.getId())
                    .variantKey(variant.getKey())
                    .isControl(variant.isControl())
                    .metrics(metrics)
                    .build());
        }
        return result;
    }

    private Map<String, BigDecimal> computeMetricsFromCounts(
                                                             List<ExperimentMetric> experimentMetrics,
                                                             Map<String, Long> eventCounts) {
        Map<String, BigDecimal> metrics = new LinkedHashMap<>();

        for (ExperimentMetric em : experimentMetrics) {
            MetricDefinition metricDef = metricDefinitionRepository.findByMetricKey(em.getKey()).orElse(null);
            if (metricDef == null) {
                continue;
            }

            BigDecimal value = computeFromCounts(metricDef, eventCounts);
            metrics.put(em.getKey(), value);
        }
        return metrics;
    }

    private BigDecimal computeFromCounts(MetricDefinition metric, Map<String, Long> eventCounts) {
        try {
            com.fasterxml.jackson.databind.JsonNode aggregation = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(metric.getAggregation());
            String type = aggregation.has("type")
                    ? aggregation.get("type").asText()
                    : "count";

            return switch (type) {
                case "count" -> {
                    String event = aggregation.get("event").asText();
                    yield BigDecimal.valueOf(eventCounts.getOrDefault(event, 0L));
                }
                case "ratio" -> {
                    String numEvent = aggregation.get("numerator_event").asText();
                    String denEvent = aggregation.get("denominator_event").asText();
                    long num = eventCounts.getOrDefault(numEvent, 0L);
                    long den = eventCounts.getOrDefault(denEvent, 0L);
                    yield den > 0
                            ? BigDecimal.valueOf(num).divide(BigDecimal.valueOf(den), 6, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO;
                }
                default -> BigDecimal.ZERO;
            };
        } catch (Exception e) {
            log.warn("Failed to compute segmented metric '{}': {}", metric.getMetricKey(), e.getMessage());
            return BigDecimal.ZERO;
        }
    }
}
