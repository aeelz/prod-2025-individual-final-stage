package com.halcyon.platform.report.service;

import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.domain.model.ExperimentMetric;
import com.halcyon.platform.experiment.domain.model.GuardrailTrigger;
import com.halcyon.platform.experiment.domain.model.Variant;
import com.halcyon.platform.experiment.domain.repository.GuardrailTriggerRepository;
import com.halcyon.platform.experiment.service.ExperimentService;
import com.halcyon.platform.metric.domain.model.MetricDefinition;
import com.halcyon.platform.metric.domain.repository.MetricDefinitionRepository;
import com.halcyon.platform.metric.service.MetricCalculationService;
import com.halcyon.platform.report.dto.response.ExperimentReportResponse;
import com.halcyon.platform.report.dto.response.MetricTimeSeriesResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReportService {

    private final ExperimentService experimentService;
    private final MetricDefinitionRepository metricDefinitionRepository;
    private final MetricCalculationService metricCalculationService;
    private final GuardrailTriggerRepository guardrailTriggerRepository;

    @Transactional(readOnly = true)
    public ExperimentReportResponse getReport(UUID experimentId, Instant from, Instant to) {
        Experiment experiment = experimentService.findById(experimentId);

        Instant reportFrom = resolveFrom(experiment, from);
        Instant reportTo = to != null
                ? to
                : Instant.now();

        List<ExperimentReportResponse.VariantReport> variantReports = buildVariantReports(experiment, reportFrom, reportTo);

        List<ExperimentReportResponse.GuardrailTriggerEntry> triggers = buildTriggerEntries(
                guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(experimentId));

        return ExperimentReportResponse.builder()
                .experimentId(experiment.getId())
                .experimentName(experiment.getName())
                .status(experiment.getStatus().name())
                .reportFrom(reportFrom)
                .reportTo(reportTo)
                .variants(variantReports)
                .guardrailTriggers(triggers)
                .build();
    }

    private List<ExperimentReportResponse.VariantReport> buildVariantReports(
                                                                             Experiment experiment,
                                                                             Instant from,
                                                                             Instant to) {
        List<ExperimentMetric> experimentMetrics = experiment.getMetrics();
        return experiment.getVariants().stream()
                .map(v -> buildVariantReport(experiment, v, experimentMetrics, from, to))
                .toList();
    }

    private ExperimentReportResponse.VariantReport buildVariantReport(
                                                                      Experiment experiment,
                                                                      Variant variant,
                                                                      List<ExperimentMetric> experimentMetrics,
                                                                      Instant from,
                                                                      Instant to) {
        Map<String, BigDecimal> metrics = new LinkedHashMap<>();
        for (ExperimentMetric em : experimentMetrics) {
            MetricDefinition metricDef = findMetricDef(em.getKey());
            if (metricDef == null)
                continue;
            BigDecimal value = metricCalculationService.computeForVariant(
                    experiment, variant.getId(), metricDef, from, to);
            metrics.put(em.getKey(), value);
        }
        return ExperimentReportResponse.VariantReport.builder()
                .variantId(variant.getId())
                .variantKey(variant.getKey())
                .isControl(variant.isControl())
                .metrics(metrics)
                .build();
    }

    @Transactional(readOnly = true)
    public MetricTimeSeriesResponse getTimeSeries(
                                                  UUID experimentId,
                                                  String granularity,
                                                  Instant from,
                                                  Instant to) {
        Experiment experiment = experimentService.findById(experimentId);

        Instant reportFrom = resolveFrom(experiment, from);
        Instant reportTo = to != null
                ? to
                : Instant.now();
        String resolvedGranularity = resolveGranularity(granularity);

        List<MetricTimeSeriesResponse.MetricSeries> series = buildMetricSeries(experiment, reportFrom, reportTo,
                resolvedGranularity);

        return MetricTimeSeriesResponse.builder()
                .experimentId(experiment.getId())
                .experimentName(experiment.getName())
                .granularity(resolvedGranularity)
                .reportFrom(reportFrom)
                .reportTo(reportTo)
                .series(series)
                .build();
    }

    private List<MetricTimeSeriesResponse.MetricSeries> buildMetricSeries(
                                                                          Experiment experiment,
                                                                          Instant from,
                                                                          Instant to,
                                                                          String granularity) {
        List<Variant> variants = experiment.getVariants();
        List<MetricTimeSeriesResponse.MetricSeries> result = new ArrayList<>();

        for (ExperimentMetric em : experiment.getMetrics()) {
            MetricDefinition metricDef = findMetricDef(em.getKey());
            if (metricDef == null)
                continue;

            Map<String, Map<Instant, BigDecimal>> variantBuckets = new LinkedHashMap<>();
            Set<Instant> allBuckets = new LinkedHashSet<>();

            for (Variant v : variants) {
                Map<Instant, BigDecimal> bucketMap = metricCalculationService.computeTimeSeriesForVariant(
                        experiment, v.getId(), metricDef, from, to, granularity);
                variantBuckets.put(v.getKey(), bucketMap);
                allBuckets.addAll(bucketMap.keySet());
            }

            List<MetricTimeSeriesResponse.Bucket> buckets = allBuckets.stream()
                    .sorted()
                    .map(bucketStart -> {
                        Map<String, BigDecimal> variantValues = new LinkedHashMap<>();
                        for (Variant v : variants) {
                            BigDecimal val = variantBuckets.get(v.getKey()).get(bucketStart);
                            if (val != null)
                                variantValues.put(v.getKey(), val);
                        }
                        return MetricTimeSeriesResponse.Bucket.builder()
                                .bucketStart(bucketStart)
                                .variants(variantValues)
                                .build();
                    })
                    .toList();

            result.add(MetricTimeSeriesResponse.MetricSeries.builder()
                    .metricKey(em.getKey())
                    .isPrimary(Boolean.TRUE.equals(em.getIsPrimary()))
                    .buckets(buckets)
                    .build());
        }
        return result;
    }

    private MetricDefinition findMetricDef(String metricKey) {
        MetricDefinition def = metricDefinitionRepository.findByMetricKey(metricKey).orElse(null);
        if (def == null)
            log.warn("Metric definition '{}' not found, skipping in report", metricKey);
        return def;
    }

    private static Instant resolveFrom(Experiment experiment, Instant from) {
        if (from != null)
            return from;
        return experiment.getStartedAt() != null
                ? experiment.getStartedAt()
                : experiment.getCreatedAt();
    }

    private static String resolveGranularity(String granularity) {
        if (granularity == null)
            return "day";
        return switch (granularity.toLowerCase()) {
            case "hour" -> "hour";
            default -> "day";
        };
    }

    private List<ExperimentReportResponse.GuardrailTriggerEntry> buildTriggerEntries(
                                                                                     List<GuardrailTrigger> triggers) {
        return triggers.stream()
                .map(t -> ExperimentReportResponse.GuardrailTriggerEntry.builder()
                        .id(t.getId())
                        .metricKey(t.getMetricKey())
                        .threshold(t.getThreshold())
                        .windowSeconds(t.getWindowSeconds())
                        .actualValue(t.getActualValue())
                        .action(t.getAction().name())
                        .triggeredAt(t.getTriggeredAt())
                        .build())
                .toList();
    }
}
