package com.halcyon.platform.metric.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.event.domain.repository.EventRepository;
import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.metric.domain.model.MetricDefinition;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("MetricCalculationService")
class MetricCalculationServiceTest {

    private EventRepository eventRepository;
    private MetricCalculationService service;

    private final UUID experimentId = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();
    private final Instant since = Instant.now().minusSeconds(3600);
    private final Instant to = Instant.now();

    @BeforeEach
    void setUp() {
        eventRepository = mock(EventRepository.class);
        service = new MetricCalculationService(new ObjectMapper(), eventRepository);
    }

    private Experiment experiment() {
        return Experiment.builder()
                .id(experimentId).status(ExperimentStatus.RUNNING)
                .salt("s").trafficPercentage(new BigDecimal("1.0")).build();
    }

    private MetricDefinition metric(String aggregationJson) {
        return MetricDefinition.builder()
                .metricKey("test_metric")
                .name("Test")
                .aggregation(aggregationJson)
                .build();
    }

    private MetricDefinition metricWithExposure(String aggregationJson, boolean requiresExposure) {
        return MetricDefinition.builder()
                .metricKey("test_metric")
                .name("Test")
                .aggregation(aggregationJson)
                .requiresExposure(requiresExposure)
                .build();
    }

    @Nested
    @DisplayName("count aggregation")
    class CountAggregation {

        @Test
        @DisplayName("count → returns event count as BigDecimal")
        void countReturnsCount() {
            when(eventRepository.countByExperiment(eq(experimentId), isNull(), eq("click"), any(), isNull(), anyInt()))
                    .thenReturn(42L);

            MetricDefinition m = metric("{\"type\":\"count\",\"event\":\"click\"}");
            BigDecimal result = service.compute(experiment(), m, since);

            assertThat(result).isEqualByComparingTo(new BigDecimal("42"));
        }

        @Test
        @DisplayName("count per variant")
        void countPerVariant() {
            when(eventRepository.countByExperiment(eq(experimentId), eq(variantId), eq("click"), any(), any(), anyInt()))
                    .thenReturn(15L);

            MetricDefinition m = metric("{\"type\":\"count\",\"event\":\"click\"}");
            BigDecimal result = service.computeForVariant(experiment(), variantId, m, since, to);

            assertThat(result).isEqualByComparingTo(new BigDecimal("15"));
        }
    }

    @Nested
    @DisplayName("ratio aggregation")
    class RatioAggregation {

        @Test
        @DisplayName("ratio → numerator / denominator")
        void ratioComputes() {
            when(eventRepository.countByExperiment(eq(experimentId), isNull(), eq("purchase"), any(), isNull(), anyInt()))
                    .thenReturn(30L);
            when(eventRepository.countByExperiment(eq(experimentId), isNull(), eq("exposure"), any(), isNull(), anyInt()))
                    .thenReturn(100L);

            MetricDefinition m = metric(
                    "{\"type\":\"ratio\",\"numerator_event\":\"purchase\",\"denominator_event\":\"exposure\"}");
            BigDecimal result = service.compute(experiment(), m, since);

            assertThat(result).isEqualByComparingTo(new BigDecimal("0.3"));
        }

        @Test
        @DisplayName("ratio с нулевым знаменателем → 0")
        void ratioZeroDenominator() {
            when(eventRepository.countByExperiment(any(), isNull(), eq("purchase"), any(), isNull(), anyInt()))
                    .thenReturn(5L);
            when(eventRepository.countByExperiment(any(), isNull(), eq("exposure"), any(), isNull(), anyInt()))
                    .thenReturn(0L);

            MetricDefinition m = metric(
                    "{\"type\":\"ratio\",\"numerator_event\":\"purchase\",\"denominator_event\":\"exposure\"}");
            BigDecimal result = service.compute(experiment(), m, since);

            assertThat(result).isEqualByComparingTo(BigDecimal.ZERO);
        }
    }

    @Nested
    @DisplayName("average aggregation")
    class AverageAggregation {

        @Test
        @DisplayName("average → delegates to avgField")
        void averageComputes() {
            when(eventRepository.avgField(eq(experimentId), isNull(), eq("latency"), eq("duration_ms"), any(), isNull(),
                    anyInt()))
                            .thenReturn(new BigDecimal("250.5"));

            MetricDefinition m = metric("{\"type\":\"average\",\"event\":\"latency\",\"field\":\"duration_ms\"}");
            BigDecimal result = service.compute(experiment(), m, since);

            assertThat(result).isEqualByComparingTo(new BigDecimal("250.5"));
        }
    }

    @Nested
    @DisplayName("unknown aggregation type")
    class UnknownType {

        @Test
        @DisplayName("unknown type → returns null")
        void unknownType() {
            MetricDefinition m = metric("{\"type\":\"percentile\",\"event\":\"x\"}");
            BigDecimal result = service.compute(experiment(), m, since);

            assertThat(result).isNull();
        }
    }

    @Nested
    @DisplayName("default aggregation type")
    class DefaultType {

        @Test
        @DisplayName("no type field → defaults to count")
        void defaultsToCount() {
            when(eventRepository.countByExperiment(any(), isNull(), eq("click"), any(), isNull(), anyInt()))
                    .thenReturn(10L);

            MetricDefinition m = metric("{\"event\":\"click\"}");
            BigDecimal result = service.compute(experiment(), m, since);

            assertThat(result).isEqualByComparingTo(new BigDecimal("10"));
        }
    }

    @Nested
    @DisplayName("error handling")
    class ErrorHandling {

        @Test
        @DisplayName("invalid JSON → returns null")
        void invalidJson() {
            MetricDefinition m = metric("{invalid json");
            BigDecimal result = service.compute(experiment(), m, since);

            assertThat(result).isNull();
        }
    }

    @Nested
    @DisplayName("attribution (requiresExposure)")
    class Attribution {

        @Test
        @DisplayName("requiresExposure=false → passes 0 to repository")
        void noExposurePassesZero() {
            when(eventRepository.countByExperiment(eq(experimentId), isNull(), eq("click"), any(), isNull(), eq(0)))
                    .thenReturn(20L);

            MetricDefinition m = metricWithExposure("{\"type\":\"count\",\"event\":\"click\"}", false);
            BigDecimal result = service.compute(experiment(), m, since);

            assertThat(result).isEqualByComparingTo(new BigDecimal("20"));
        }

        @Test
        @DisplayName("requiresExposure=true → passes 1 to repository")
        void exposureRequiredPassesOne() {
            when(eventRepository.countByExperiment(eq(experimentId), isNull(), eq("click"), any(), isNull(), eq(1)))
                    .thenReturn(8L);

            MetricDefinition m = metricWithExposure("{\"type\":\"count\",\"event\":\"click\"}", true);
            BigDecimal result = service.compute(experiment(), m, since);

            assertThat(result).isEqualByComparingTo(new BigDecimal("8"));
        }
    }

    @Nested
    @DisplayName("computeTimeSeriesForVariant")
    class TimeSeries {

        private final Instant day1 = Instant.parse("2025-01-01T00:00:00Z");
        private final Instant day2 = Instant.parse("2025-01-02T00:00:00Z");

        @Test
        @DisplayName("count time-series → returns per-bucket counts")
        void countTimeSeries() {
            Object[] row1 = { Timestamp.from(day1), 10L };
            Object[] row2 = { Timestamp.from(day2), 25L };

            when(eventRepository.countByExperimentPerBucket(
                    eq(experimentId), eq(variantId), eq("click"), eq(since), eq(to), eq("day"), anyInt()))
                            .thenReturn(List.of(row1, row2));

            MetricDefinition m = metric("{\"type\":\"count\",\"event\":\"click\"}");
            Map<Instant, BigDecimal> result = service.computeTimeSeriesForVariant(experiment(), variantId, m, since, to, "day");

            assertThat(result).hasSize(2);
            assertThat(result.get(day1)).isEqualByComparingTo(new BigDecimal("10"));
            assertThat(result.get(day2)).isEqualByComparingTo(new BigDecimal("25"));
        }

        @Test
        @DisplayName("average time-series → returns per-bucket averages")
        void avgTimeSeries() {
            Object[] row1 = { Timestamp.from(day1), new BigDecimal("150.0") };
            Object[] row2 = { Timestamp.from(day2), new BigDecimal("200.0") };

            when(eventRepository.avgFieldPerBucket(
                    eq(experimentId), eq(variantId), eq("latency"), eq("duration_ms"),
                    eq(since), eq(to), eq("hour"), anyInt()))
                            .thenReturn(List.of(row1, row2));

            MetricDefinition m = metric("{\"type\":\"average\",\"event\":\"latency\",\"field\":\"duration_ms\"}");
            Map<Instant, BigDecimal> result = service.computeTimeSeriesForVariant(experiment(), variantId, m, since, to, "hour");

            assertThat(result).hasSize(2);
            assertThat(result.get(day1)).isEqualByComparingTo(new BigDecimal("150.0"));
        }

        @Test
        @DisplayName("unknown type → returns empty map")
        void unknownTypeReturnsEmpty() {
            MetricDefinition m = metric("{\"type\":\"percentile\",\"event\":\"x\"}");
            Map<Instant, BigDecimal> result = service.computeTimeSeriesForVariant(experiment(), variantId, m, since, to, "day");

            assertThat(result).isEmpty();
        }
    }
}
