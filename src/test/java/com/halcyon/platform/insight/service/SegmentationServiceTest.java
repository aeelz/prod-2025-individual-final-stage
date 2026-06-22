package com.halcyon.platform.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.event.domain.repository.EventRepository;
import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.domain.model.ExperimentMetric;
import com.halcyon.platform.experiment.domain.model.Variant;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.experiment.service.ExperimentService;
import com.halcyon.platform.insight.dto.response.SegmentedReportResponse;
import com.halcyon.platform.metric.domain.model.MetricDefinition;
import com.halcyon.platform.metric.domain.repository.MetricDefinitionRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("SegmentationService")
class SegmentationServiceTest {

    private EventRepository eventRepository;
    private ExperimentService experimentService;
    private MetricDefinitionRepository metricDefinitionRepository;
    private SegmentationService service;

    private final UUID experimentId = UUID.randomUUID();
    private final UUID variantId1 = UUID.randomUUID();
    private final UUID variantId2 = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        eventRepository = mock(EventRepository.class);
        experimentService = mock(ExperimentService.class);
        metricDefinitionRepository = mock(MetricDefinitionRepository.class);
        service = new SegmentationService(eventRepository, experimentService, metricDefinitionRepository);
    }

    private Experiment buildExperiment() {
        Variant v1 = Variant.builder().id(variantId1).key("control").isControl(true)
                .weight(new BigDecimal("0.5")).value("green").build();
        Variant v2 = Variant.builder().id(variantId2).key("treatment").isControl(false)
                .weight(new BigDecimal("0.5")).value("red").build();
        ExperimentMetric metric = ExperimentMetric.builder().key("click_rate").isPrimary(true).build();

        return Experiment.builder()
                .id(experimentId)
                .name("Test")
                .status(ExperimentStatus.RUNNING)
                .salt("salt")
                .trafficPercentage(new BigDecimal("1.0"))
                .variants(List.of(v1, v2))
                .metrics(List.of(metric))
                .startedAt(Instant.parse("2025-01-01T00:00:00Z"))
                .createdAt(Instant.parse("2024-12-01T00:00:00Z"))
                .build();
    }

    @Test
    @DisplayName("segments by country with ratio metric")
    void segmentByCountry() {
        Experiment exp = buildExperiment();
        Instant from = Instant.parse("2025-01-01T00:00:00Z");
        Instant to = Instant.parse("2025-02-01T00:00:00Z");

        when(experimentService.findById(experimentId)).thenReturn(exp);

        MetricDefinition metricDef = MetricDefinition.builder()
                .metricKey("click_rate").name("Click Rate")
                .aggregation("{\"type\":\"ratio\",\"numerator_event\":\"click\",\"denominator_event\":\"exposure\"}")
                .build();
        when(metricDefinitionRepository.findByMetricKey("click_rate")).thenReturn(Optional.of(metricDef));

        when(eventRepository.countBySegment(eq(experimentId), eq("country"), any(), any()))
                .thenReturn(List.of(
                        new Object[] { "US", variantId1, "click", 10L },
                        new Object[] { "US", variantId1, "exposure", 100L },
                        new Object[] { "US", variantId2, "click", 20L },
                        new Object[] { "US", variantId2, "exposure", 80L },
                        new Object[] { "DE", variantId1, "click", 5L },
                        new Object[] { "DE", variantId1, "exposure", 50L }));

        SegmentedReportResponse response = service.getSegmentedReport(experimentId, "country", from, to);

        assertThat(response.getExperimentId()).isEqualTo(experimentId);
        assertThat(response.getSegmentKey()).isEqualTo("country");
        assertThat(response.getSegments()).hasSize(2);

        SegmentedReportResponse.Segment usSegment = response.getSegments().stream()
                .filter(s -> s.getSegmentValue().equals("US")).findFirst().orElseThrow();
        assertThat(usSegment.getVariants()).hasSize(2);

        SegmentedReportResponse.VariantMetrics usControl = usSegment.getVariants().stream()
                .filter(SegmentedReportResponse.VariantMetrics::isControl).findFirst().orElseThrow();
        assertThat(usControl.getMetrics().get("click_rate")).isEqualByComparingTo(new BigDecimal("0.1"));
    }

    @Test
    @DisplayName("missing key returns empty segments")
    void missingKeyReturnsEmpty() {
        Experiment exp = buildExperiment();
        when(experimentService.findById(experimentId)).thenReturn(exp);
        when(eventRepository.countBySegment(eq(experimentId), eq("nonexistent"), any(), any()))
                .thenReturn(Collections.emptyList());

        SegmentedReportResponse response = service.getSegmentedReport(
                experimentId, "nonexistent",
                Instant.parse("2025-01-01T00:00:00Z"), Instant.parse("2025-02-01T00:00:00Z"));

        assertThat(response.getSegments()).isEmpty();
    }

    @Test
    @DisplayName("getAvailableKeys returns discovered keys")
    void availableKeys() {
        when(experimentService.findById(experimentId)).thenReturn(buildExperiment());
        when(eventRepository.findDistinctPropertyKeys(experimentId))
                .thenReturn(List.of("country", "platform", "version"));

        List<String> keys = service.getAvailableKeys(experimentId);

        assertThat(keys).containsExactly("country", "platform", "version");
    }
}
