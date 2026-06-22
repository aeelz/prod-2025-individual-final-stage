package com.halcyon.platform.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.report.dto.response.ExperimentReportResponse;
import com.halcyon.platform.report.service.ReportService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ExportService")
class ExportServiceTest {

    private ReportService reportService;
    private ExportService service;

    private final UUID experimentId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        reportService = mock(ReportService.class);
        service = new ExportService(reportService);
    }

    @Test
    @DisplayName("CSV has correct headers and data")
    void csvFormat() {
        Instant from = Instant.parse("2025-01-01T00:00:00Z");
        Instant to = Instant.parse("2025-02-01T00:00:00Z");

        Map<String, BigDecimal> controlMetrics = new LinkedHashMap<>();
        controlMetrics.put("click_rate", new BigDecimal("0.234000"));

        Map<String, BigDecimal> treatmentMetrics = new LinkedHashMap<>();
        treatmentMetrics.put("click_rate", new BigDecimal("0.312000"));

        ExperimentReportResponse report = ExperimentReportResponse.builder()
                .experimentId(experimentId)
                .experimentName("Test")
                .status("RUNNING")
                .reportFrom(from)
                .reportTo(to)
                .variants(List.of(
                        ExperimentReportResponse.VariantReport.builder()
                                .variantId(UUID.randomUUID())
                                .variantKey("blue")
                                .isControl(true)
                                .metrics(controlMetrics)
                                .build(),
                        ExperimentReportResponse.VariantReport.builder()
                                .variantId(UUID.randomUUID())
                                .variantKey("red")
                                .isControl(false)
                                .metrics(treatmentMetrics)
                                .build()))
                .build();

        when(reportService.getReport(experimentId, from, to)).thenReturn(report);

        String csv = service.exportReportCsv(experimentId, from, to);

        String[] lines = csv.split("\n");
        assertThat(lines[0]).isEqualTo("variant_key,is_control,metric_key,value");
        assertThat(lines[1]).isEqualTo("blue,true,click_rate,0.234000");
        assertThat(lines[2]).isEqualTo("red,false,click_rate,0.312000");
    }

    @Test
    @DisplayName("empty report produces only header")
    void emptyReport() {
        Instant from = Instant.parse("2025-01-01T00:00:00Z");
        Instant to = Instant.parse("2025-02-01T00:00:00Z");

        ExperimentReportResponse report = ExperimentReportResponse.builder()
                .experimentId(experimentId)
                .variants(List.of())
                .build();

        when(reportService.getReport(experimentId, from, to)).thenReturn(report);

        String csv = service.exportReportCsv(experimentId, from, to);

        assertThat(csv.trim()).isEqualTo("variant_key,is_control,metric_key,value");
    }
}
