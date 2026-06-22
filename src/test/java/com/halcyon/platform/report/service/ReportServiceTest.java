package com.halcyon.platform.report.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.experiment.domain.model.*;
import com.halcyon.platform.experiment.domain.repository.GuardrailTriggerRepository;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.experiment.service.ExperimentService;
import com.halcyon.platform.metric.domain.model.MetricDefinition;
import com.halcyon.platform.metric.domain.repository.MetricDefinitionRepository;
import com.halcyon.platform.metric.service.MetricCalculationService;
import com.halcyon.platform.report.dto.response.ExperimentReportResponse;
import com.halcyon.platform.report.dto.response.MetricTimeSeriesResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("ReportService")
class ReportServiceTest {

    private ExperimentService experimentService;
    private MetricDefinitionRepository metricDefinitionRepository;
    private MetricCalculationService metricCalculationService;
    private GuardrailTriggerRepository guardrailTriggerRepository;
    private ReportService service;

    private final UUID experimentId = UUID.randomUUID();
    private final UUID variantId1 = UUID.randomUUID();
    private final UUID variantId2 = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        experimentService = mock(ExperimentService.class);
        metricDefinitionRepository = mock(MetricDefinitionRepository.class);
        metricCalculationService = mock(MetricCalculationService.class);
        guardrailTriggerRepository = mock(GuardrailTriggerRepository.class);
        service = new ReportService(experimentService, metricDefinitionRepository,
                metricCalculationService, guardrailTriggerRepository);
    }

    private Experiment buildExperiment() {
        Variant control = Variant.builder().id(variantId1).key("control").isControl(true)
                .value("green").weight(new BigDecimal("0.5")).build();
        Variant treatment = Variant.builder().id(variantId2).key("treatment").isControl(false)
                .value("red").weight(new BigDecimal("0.5")).build();
        ExperimentMetric metric = ExperimentMetric.builder().key("ctr").isPrimary(true).build();

        return Experiment.builder()
                .id(experimentId)
                .name("Test Exp")
                .status(ExperimentStatus.RUNNING)
                .salt("salt")
                .trafficPercentage(new BigDecimal("1.0"))
                .variants(List.of(control, treatment))
                .metrics(List.of(metric))
                .guardrails(List.of())
                .startedAt(Instant.parse("2025-01-01T00:00:00Z"))
                .createdAt(Instant.parse("2024-12-01T00:00:00Z"))
                .build();
    }

    private MetricDefinition ctrDef(boolean requiresExposure) {
        return MetricDefinition.builder()
                .metricKey("ctr").name("CTR")
                .aggregation("{\"type\":\"count\",\"event\":\"click\"}")
                .requiresExposure(requiresExposure)
                .build();
    }

    @Nested
    @DisplayName("getReport")
    class GetReport {

        @Test
        @DisplayName("with explicit from/to → uses provided range")
        void explicitRange() {
            Experiment exp = buildExperiment();
            Instant from = Instant.parse("2025-01-15T00:00:00Z");
            Instant to = Instant.parse("2025-02-01T00:00:00Z");

            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(experimentId))
                    .thenReturn(List.of());
            when(metricDefinitionRepository.findByMetricKey("ctr"))
                    .thenReturn(Optional.of(ctrDef(false)));
            when(metricCalculationService.computeForVariant(eq(exp), any(), any(), eq(from), eq(to)))
                    .thenReturn(new BigDecimal("0.15"));

            ExperimentReportResponse report = service.getReport(experimentId, from, to);

            assertThat(report.getExperimentId()).isEqualTo(experimentId);
            assertThat(report.getExperimentName()).isEqualTo("Test Exp");
            assertThat(report.getStatus()).isEqualTo("RUNNING");
            assertThat(report.getReportFrom()).isEqualTo(from);
            assertThat(report.getReportTo()).isEqualTo(to);
            assertThat(report.getVariants()).hasSize(2);
        }

        @Test
        @DisplayName("null from/to → defaults to startedAt and now")
        void defaultRange() {
            Experiment exp = buildExperiment();

            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(experimentId))
                    .thenReturn(List.of());
            when(metricDefinitionRepository.findByMetricKey("ctr"))
                    .thenReturn(Optional.of(ctrDef(false)));
            when(metricCalculationService.computeForVariant(any(), any(), any(), any(), any()))
                    .thenReturn(BigDecimal.ZERO);

            ExperimentReportResponse report = service.getReport(experimentId, null, null);

            assertThat(report.getReportFrom()).isEqualTo(exp.getStartedAt());
            assertThat(report.getReportTo()).isNotNull();
        }

        @Test
        @DisplayName("null startedAt → falls back to createdAt")
        void fallbackToCreatedAt() {
            Experiment exp = buildExperiment();
            exp.setStartedAt(null);

            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(experimentId))
                    .thenReturn(List.of());
            when(metricDefinitionRepository.findByMetricKey("ctr")).thenReturn(Optional.empty());

            ExperimentReportResponse report = service.getReport(experimentId, null, null);

            assertThat(report.getReportFrom()).isEqualTo(exp.getCreatedAt());
        }

        @Test
        @DisplayName("variant reports contain metric values")
        void variantMetrics() {
            Experiment exp = buildExperiment();
            Instant from = Instant.parse("2025-01-01T00:00:00Z");
            Instant to = Instant.parse("2025-02-01T00:00:00Z");
            MetricDefinition metricDef = ctrDef(false);

            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(experimentId))
                    .thenReturn(List.of());
            when(metricDefinitionRepository.findByMetricKey("ctr")).thenReturn(Optional.of(metricDef));
            when(metricCalculationService.computeForVariant(eq(exp), eq(variantId1), eq(metricDef), eq(from), eq(to)))
                    .thenReturn(new BigDecimal("0.10"));
            when(metricCalculationService.computeForVariant(eq(exp), eq(variantId2), eq(metricDef), eq(from), eq(to)))
                    .thenReturn(new BigDecimal("0.25"));

            ExperimentReportResponse report = service.getReport(experimentId, from, to);

            ExperimentReportResponse.VariantReport controlReport = report.getVariants().stream()
                    .filter(ExperimentReportResponse.VariantReport::isControl).findFirst().orElseThrow();
            ExperimentReportResponse.VariantReport treatmentReport = report.getVariants().stream()
                    .filter(v -> !v.isControl()).findFirst().orElseThrow();

            assertThat(controlReport.getMetrics().get("ctr")).isEqualByComparingTo(new BigDecimal("0.10"));
            assertThat(treatmentReport.getMetrics().get("ctr")).isEqualByComparingTo(new BigDecimal("0.25"));
        }

        @Test
        @DisplayName("unknown metric definition → skipped in report")
        void unknownMetricSkipped() {
            Experiment exp = buildExperiment();

            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(experimentId))
                    .thenReturn(List.of());
            when(metricDefinitionRepository.findByMetricKey("ctr")).thenReturn(Optional.empty());

            ExperimentReportResponse report = service.getReport(experimentId,
                    Instant.parse("2025-01-01T00:00:00Z"), Instant.parse("2025-02-01T00:00:00Z"));

            assertThat(report.getVariants()).hasSize(2);
            report.getVariants().forEach(v -> assertThat(v.getMetrics()).isEmpty());
        }

        @Test
        @DisplayName("guardrail triggers → included in report")
        void guardrailTriggers() {
            Experiment exp = buildExperiment();

            GuardrailTrigger trigger = GuardrailTrigger.builder()
                    .id(UUID.randomUUID()).experimentId(experimentId)
                    .metricKey("error_rate").threshold(new BigDecimal("0.05"))
                    .windowSeconds(3600).actualValue(new BigDecimal("0.08"))
                    .action(Guardrail.Action.PAUSE).triggeredAt(Instant.now())
                    .build();

            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(experimentId))
                    .thenReturn(List.of(trigger));
            when(metricDefinitionRepository.findByMetricKey("ctr")).thenReturn(Optional.empty());

            ExperimentReportResponse report = service.getReport(experimentId,
                    Instant.parse("2025-01-01T00:00:00Z"), Instant.parse("2025-02-01T00:00:00Z"));

            assertThat(report.getGuardrailTriggers()).hasSize(1);
            ExperimentReportResponse.GuardrailTriggerEntry entry = report.getGuardrailTriggers().getFirst();
            assertThat(entry.getMetricKey()).isEqualTo("error_rate");
            assertThat(entry.getThreshold()).isEqualByComparingTo(new BigDecimal("0.05"));
            assertThat(entry.getActualValue()).isEqualByComparingTo(new BigDecimal("0.08"));
            assertThat(entry.getAction()).isEqualTo("PAUSE");
        }
    }

    @Nested
    @DisplayName("getTimeSeries")
    class GetTimeSeries {

        private final Instant from = Instant.parse("2025-01-01T00:00:00Z");
        private final Instant to = Instant.parse("2025-01-03T00:00:00Z");
        private final Instant day1 = Instant.parse("2025-01-01T00:00:00Z");
        private final Instant day2 = Instant.parse("2025-01-02T00:00:00Z");

        @Test
        @DisplayName("returns buckets with per-variant values for each metric")
        void returnsBuckets() {
            Experiment exp = buildExperiment();
            MetricDefinition metricDef = ctrDef(false);

            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(metricDefinitionRepository.findByMetricKey("ctr")).thenReturn(Optional.of(metricDef));
            when(metricCalculationService.computeTimeSeriesForVariant(
                    eq(exp), eq(variantId1), eq(metricDef), eq(from), eq(to), eq("day")))
                            .thenReturn(Map.of(day1, BigDecimal.valueOf(10), day2, BigDecimal.valueOf(15)));
            when(metricCalculationService.computeTimeSeriesForVariant(
                    eq(exp), eq(variantId2), eq(metricDef), eq(from), eq(to), eq("day")))
                            .thenReturn(Map.of(day1, BigDecimal.valueOf(20), day2, BigDecimal.valueOf(25)));

            MetricTimeSeriesResponse response = service.getTimeSeries(experimentId, "day", from, to);

            assertThat(response.getExperimentId()).isEqualTo(experimentId);
            assertThat(response.getGranularity()).isEqualTo("day");
            assertThat(response.getSeries()).hasSize(1);

            MetricTimeSeriesResponse.MetricSeries series = response.getSeries().getFirst();
            assertThat(series.getMetricKey()).isEqualTo("ctr");
            assertThat(series.isPrimary()).isTrue();
            assertThat(series.getBuckets()).hasSize(2);

            MetricTimeSeriesResponse.Bucket firstBucket = series.getBuckets().getFirst();
            assertThat(firstBucket.getBucketStart()).isEqualTo(day1);
            assertThat(firstBucket.getVariants()).containsKeys("control", "treatment");
        }

        @Test
        @DisplayName("granularity defaults to 'day' when null or unknown")
        void granularityDefault() {
            Experiment exp = buildExperiment();
            MetricDefinition metricDef = ctrDef(false);

            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(metricDefinitionRepository.findByMetricKey("ctr")).thenReturn(Optional.of(metricDef));
            when(metricCalculationService.computeTimeSeriesForVariant(any(), any(), any(), any(), any(), eq("day")))
                    .thenReturn(Map.of());

            assertThat(service.getTimeSeries(experimentId, null, from, to).getGranularity()).isEqualTo("day");
            assertThat(service.getTimeSeries(experimentId, "month", from, to).getGranularity()).isEqualTo("day");
        }

        @Test
        @DisplayName("'hour' granularity is passed through")
        void hourGranularity() {
            Experiment exp = buildExperiment();
            MetricDefinition metricDef = ctrDef(false);

            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(metricDefinitionRepository.findByMetricKey("ctr")).thenReturn(Optional.of(metricDef));
            when(metricCalculationService.computeTimeSeriesForVariant(any(), any(), any(), any(), any(), eq("hour")))
                    .thenReturn(Map.of());

            assertThat(service.getTimeSeries(experimentId, "hour", from, to).getGranularity()).isEqualTo("hour");
        }

        @Test
        @DisplayName("unknown metric definition skipped in series")
        void unknownMetricSkipped() {
            Experiment exp = buildExperiment();

            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(metricDefinitionRepository.findByMetricKey("ctr")).thenReturn(Optional.empty());

            MetricTimeSeriesResponse response = service.getTimeSeries(experimentId, "day", from, to);
            assertThat(response.getSeries()).isEmpty();
        }
    }
}
