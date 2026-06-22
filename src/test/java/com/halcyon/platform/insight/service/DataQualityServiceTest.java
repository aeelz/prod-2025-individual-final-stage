package com.halcyon.platform.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.decide.domain.repository.DecisionRepository;
import com.halcyon.platform.event.domain.repository.EventAuditLogRepository;
import com.halcyon.platform.event.domain.repository.EventRepository;
import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.domain.model.Variant;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.experiment.service.ExperimentService;
import com.halcyon.platform.insight.dto.response.DataQualityResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("DataQualityService")
class DataQualityServiceTest {

    private EventAuditLogRepository auditLogRepository;
    private EventRepository eventRepository;
    private DecisionRepository decisionRepository;
    private ExperimentService experimentService;
    private DataQualityService service;

    private final UUID experimentId = UUID.randomUUID();
    private final UUID variantId1 = UUID.randomUUID();
    private final UUID variantId2 = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        auditLogRepository = mock(EventAuditLogRepository.class);
        eventRepository = mock(EventRepository.class);
        decisionRepository = mock(DecisionRepository.class);
        experimentService = mock(ExperimentService.class);
        service = new DataQualityService(auditLogRepository, eventRepository, decisionRepository, experimentService);
    }

    private Experiment buildExperiment() {
        Variant v1 = Variant.builder().id(variantId1).key("control").isControl(true)
                .weight(new BigDecimal("0.5000")).build();
        Variant v2 = Variant.builder().id(variantId2).key("treatment").isControl(false)
                .weight(new BigDecimal("0.5000")).build();
        return Experiment.builder()
                .id(experimentId)
                .name("Test")
                .status(ExperimentStatus.RUNNING)
                .salt("salt")
                .trafficPercentage(new BigDecimal("1.0"))
                .variants(List.of(v1, v2))
                .startedAt(Instant.parse("2025-01-01T00:00:00Z"))
                .createdAt(Instant.parse("2024-12-01T00:00:00Z"))
                .build();
    }

    @Test
    @DisplayName("computes rejection and duplicate rates")
    void computesRates() {
        when(experimentService.findById(experimentId)).thenReturn(buildExperiment());
        when(auditLogRepository.countByExperimentId(experimentId)).thenReturn(100L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "ACCEPTED")).thenReturn(80L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "REJECTED")).thenReturn(15L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "DUPLICATE")).thenReturn(5L);
        when(auditLogRepository.findTopRejectionReasons(experimentId, 5)).thenReturn(List.of());
        when(eventRepository.countByExperimentId(experimentId)).thenReturn(80L);
        when(eventRepository.countByExperimentIdAndExposureConfirmed(experimentId, true)).thenReturn(60L);
        when(decisionRepository.countByExperimentId(experimentId)).thenReturn(200L);
        when(decisionRepository.countByExperimentIdAndVariantId(experimentId, variantId1)).thenReturn(100L);
        when(decisionRepository.countByExperimentIdAndVariantId(experimentId, variantId2)).thenReturn(100L);

        DataQualityResponse response = service.getDataQuality(experimentId);

        assertThat(response.getTotalEvents()).isEqualTo(100);
        assertThat(response.getAcceptedEvents()).isEqualTo(80);
        assertThat(response.getRejectedEvents()).isEqualTo(15);
        assertThat(response.getDuplicateEvents()).isEqualTo(5);
        assertThat(response.getRejectionRate()).isEqualByComparingTo(new BigDecimal("0.15"));
        assertThat(response.getDuplicateRate()).isEqualByComparingTo(new BigDecimal("0.05"));
    }

    @Test
    @DisplayName("empty audit log returns zero rates")
    void emptyAuditLog() {
        when(experimentService.findById(experimentId)).thenReturn(buildExperiment());
        when(auditLogRepository.countByExperimentId(experimentId)).thenReturn(0L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "ACCEPTED")).thenReturn(0L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "REJECTED")).thenReturn(0L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "DUPLICATE")).thenReturn(0L);
        when(auditLogRepository.findTopRejectionReasons(experimentId, 5)).thenReturn(List.of());
        when(eventRepository.countByExperimentId(experimentId)).thenReturn(0L);
        when(eventRepository.countByExperimentIdAndExposureConfirmed(experimentId, true)).thenReturn(0L);
        when(decisionRepository.countByExperimentId(experimentId)).thenReturn(0L);
        when(decisionRepository.countByExperimentIdAndVariantId(experimentId, variantId1)).thenReturn(0L);
        when(decisionRepository.countByExperimentIdAndVariantId(experimentId, variantId2)).thenReturn(0L);

        DataQualityResponse response = service.getDataQuality(experimentId);

        assertThat(response.getRejectionRate()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.getDuplicateRate()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.getAttributionCompleteness()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("attribution completeness ratio")
    void attributionCompleteness() {
        when(experimentService.findById(experimentId)).thenReturn(buildExperiment());
        when(auditLogRepository.countByExperimentId(experimentId)).thenReturn(50L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "ACCEPTED")).thenReturn(50L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "REJECTED")).thenReturn(0L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "DUPLICATE")).thenReturn(0L);
        when(auditLogRepository.findTopRejectionReasons(experimentId, 5)).thenReturn(List.of());
        when(eventRepository.countByExperimentId(experimentId)).thenReturn(50L);
        when(eventRepository.countByExperimentIdAndExposureConfirmed(experimentId, true)).thenReturn(40L);
        when(decisionRepository.countByExperimentId(experimentId)).thenReturn(100L);
        when(decisionRepository.countByExperimentIdAndVariantId(experimentId, variantId1)).thenReturn(50L);
        when(decisionRepository.countByExperimentIdAndVariantId(experimentId, variantId2)).thenReturn(50L);

        DataQualityResponse response = service.getDataQuality(experimentId);

        assertThat(response.getAttributionCompleteness()).isEqualByComparingTo(new BigDecimal("0.8"));
    }

    @Test
    @DisplayName("traffic skew detection")
    void trafficSkew() {
        when(experimentService.findById(experimentId)).thenReturn(buildExperiment());
        when(auditLogRepository.countByExperimentId(experimentId)).thenReturn(10L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "ACCEPTED")).thenReturn(10L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "REJECTED")).thenReturn(0L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "DUPLICATE")).thenReturn(0L);
        when(auditLogRepository.findTopRejectionReasons(experimentId, 5)).thenReturn(List.of());
        when(eventRepository.countByExperimentId(experimentId)).thenReturn(10L);
        when(eventRepository.countByExperimentIdAndExposureConfirmed(experimentId, true)).thenReturn(10L);
        when(decisionRepository.countByExperimentId(experimentId)).thenReturn(200L);
        when(decisionRepository.countByExperimentIdAndVariantId(experimentId, variantId1)).thenReturn(120L);
        when(decisionRepository.countByExperimentIdAndVariantId(experimentId, variantId2)).thenReturn(80L);

        DataQualityResponse response = service.getDataQuality(experimentId);

        assertThat(response.getTrafficSkew()).hasSize(2);
        DataQualityResponse.VariantSkew controlSkew = response.getTrafficSkew().stream()
                .filter(s -> s.getVariantKey().equals("control")).findFirst().orElseThrow();
        assertThat(controlSkew.getExpectedPercent()).isEqualByComparingTo(new BigDecimal("50"));
        assertThat(controlSkew.getActualPercent()).isEqualByComparingTo(new BigDecimal("60"));
        assertThat(controlSkew.getSkewPercent()).isEqualByComparingTo(new BigDecimal("10"));
    }

    @Test
    @DisplayName("top rejection reasons returned")
    void topRejectionReasons() {
        when(experimentService.findById(experimentId)).thenReturn(buildExperiment());
        when(auditLogRepository.countByExperimentId(experimentId)).thenReturn(50L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "ACCEPTED")).thenReturn(30L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "REJECTED")).thenReturn(20L);
        when(auditLogRepository.countByExperimentIdAndOutcome(experimentId, "DUPLICATE")).thenReturn(0L);
        when(auditLogRepository.findTopRejectionReasons(experimentId, 5))
                .thenReturn(List.of(
                        new Object[] { "Decision not found", 12L },
                        new Object[] { "Unknown event type", 8L }));
        when(eventRepository.countByExperimentId(experimentId)).thenReturn(30L);
        when(eventRepository.countByExperimentIdAndExposureConfirmed(experimentId, true)).thenReturn(30L);
        when(decisionRepository.countByExperimentId(experimentId)).thenReturn(100L);
        when(decisionRepository.countByExperimentIdAndVariantId(experimentId, variantId1)).thenReturn(50L);
        when(decisionRepository.countByExperimentIdAndVariantId(experimentId, variantId2)).thenReturn(50L);

        DataQualityResponse response = service.getDataQuality(experimentId);

        assertThat(response.getTopRejectionReasons()).hasSize(2);
        assertThat(response.getTopRejectionReasons().getFirst().getReason()).isEqualTo("Decision not found");
        assertThat(response.getTopRejectionReasons().getFirst().getCount()).isEqualTo(12);
    }
}
