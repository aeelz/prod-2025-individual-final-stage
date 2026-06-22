package com.halcyon.platform.report.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.report.dto.response.ExperimentReportResponse;
import com.halcyon.platform.report.dto.response.MetricTimeSeriesResponse;
import com.halcyon.platform.report.service.ReportService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

@DisplayName("ReportController")
class ReportControllerTest {

    private ReportService service;
    private ReportController controller;

    @BeforeEach
    void setUp() {
        service = mock(ReportService.class);
        controller = new ReportController(service);
    }

    @Test
    @DisplayName("getReport → 200")
    void getReport() {
        UUID expId = UUID.randomUUID();
        Instant from = Instant.now().minusSeconds(3600);
        Instant to = Instant.now();

        var response = ExperimentReportResponse.builder()
                .experimentId(expId).experimentName("Test")
                .status("RUNNING").variants(List.of()).guardrailTriggers(List.of())
                .build();
        when(service.getReport(expId, from, to)).thenReturn(response);

        var result = controller.getReport(expId, from, to);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(result.getBody());
        assertThat(result.getBody().getExperimentId()).isEqualTo(expId);
    }

    @Test
    @DisplayName("getTimeSeries → 200 with granularity and series")
    void getTimeSeries() {
        UUID expId = UUID.randomUUID();
        Instant from = Instant.now().minusSeconds(86400);
        Instant to = Instant.now();

        var response = MetricTimeSeriesResponse.builder()
                .experimentId(expId).experimentName("Test")
                .granularity("day").reportFrom(from).reportTo(to)
                .series(List.of())
                .build();
        when(service.getTimeSeries(expId, "day", from, to)).thenReturn(response);

        var result = controller.getTimeSeries(expId, "day", from, to);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(result.getBody());
        assertThat(result.getBody().getGranularity()).isEqualTo("day");
        assertThat(result.getBody().getExperimentId()).isEqualTo(expId);
    }
}
