package com.halcyon.platform.insight.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.insight.dto.response.DataQualityResponse;
import com.halcyon.platform.insight.dto.response.SegmentedReportResponse;
import com.halcyon.platform.insight.service.DataQualityService;
import com.halcyon.platform.insight.service.ExportService;
import com.halcyon.platform.insight.service.SegmentationService;
import com.halcyon.platform.insight.service.ShareableLinkService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

@DisplayName("InsightController")
class InsightControllerTest {

    private DataQualityService dataQualityService;
    private SegmentationService segmentationService;
    private ExportService exportService;
    private ShareableLinkService shareableLinkService;
    private InsightController controller;

    @BeforeEach
    void setUp() {
        dataQualityService = mock(DataQualityService.class);
        segmentationService = mock(SegmentationService.class);
        exportService = mock(ExportService.class);
        shareableLinkService = mock(ShareableLinkService.class);
        controller = new InsightController(dataQualityService, segmentationService, exportService, shareableLinkService);
    }

    @Test
    @DisplayName("getDataQuality → 200")
    void getDataQuality() {
        UUID expId = UUID.randomUUID();
        DataQualityResponse response = DataQualityResponse.builder()
                .totalEvents(100).acceptedEvents(80).rejectedEvents(15).duplicateEvents(5)
                .rejectionRate(new BigDecimal("0.15")).duplicateRate(new BigDecimal("0.05"))
                .attributionCompleteness(new BigDecimal("0.75"))
                .topRejectionReasons(List.of()).trafficSkew(List.of())
                .build();
        when(dataQualityService.getDataQuality(expId)).thenReturn(response);

        var result = controller.getDataQuality(expId);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getTotalEvents()).isEqualTo(100);
    }

    @Test
    @DisplayName("getSegmentKeys → 200")
    void getSegmentKeys() {
        UUID expId = UUID.randomUUID();
        when(segmentationService.getAvailableKeys(expId)).thenReturn(List.of("country", "platform"));

        var result = controller.getSegmentKeys(expId);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).containsExactly("country", "platform");
    }

    @Test
    @DisplayName("getSegmentedReport → 200")
    void getSegmentedReport() {
        UUID expId = UUID.randomUUID();
        Instant from = Instant.now().minusSeconds(3600);
        Instant to = Instant.now();

        SegmentedReportResponse response = SegmentedReportResponse.builder()
                .experimentId(expId).segmentKey("country").segments(List.of())
                .build();
        when(segmentationService.getSegmentedReport(eq(expId), eq("country"), any(), any()))
                .thenReturn(response);

        var result = controller.getSegmentedReport(expId, "country", from, to);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getSegmentKey()).isEqualTo("country");
    }

    @Test
    @DisplayName("exportReport → 200 with CSV content")
    void exportReport() {
        UUID expId = UUID.randomUUID();
        Instant from = Instant.now().minusSeconds(3600);
        Instant to = Instant.now();

        when(exportService.exportReportCsv(expId, from, to))
                .thenReturn("variant_key,is_control,metric_key,value\nblue,true,ctr,0.15\n");

        var result = controller.exportReport(expId, from, to);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getHeaders().getContentType().toString()).contains("text/csv");
        assertThat(new String(result.getBody())).contains("variant_key,is_control,metric_key,value");
    }
}
