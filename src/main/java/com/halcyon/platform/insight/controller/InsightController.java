package com.halcyon.platform.insight.controller;

import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.insight.dto.response.DataQualityResponse;
import com.halcyon.platform.insight.dto.response.ReportShareLinkResponse;
import com.halcyon.platform.insight.dto.response.SegmentedReportResponse;
import com.halcyon.platform.insight.service.DataQualityService;
import com.halcyon.platform.insight.service.ExportService;
import com.halcyon.platform.insight.service.SegmentationService;
import com.halcyon.platform.insight.service.ShareableLinkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/experiments")
@RequiredArgsConstructor
@Tag(name = "Insights", description = "Data quality, segmentation and export")
public class InsightController {

    private final DataQualityService dataQualityService;
    private final SegmentationService segmentationService;
    private final ExportService exportService;
    private final ShareableLinkService shareableLinkService;

    @Operation(summary = "Data quality indicators",
            description = "Returns rejection rate, duplicate rate, attribution completeness, traffic skew")
    @ApiResponse(responseCode = "200", description = "Data quality report")
    @ApiResponse(responseCode = "404", description = "Experiment not found")
    @GetMapping("/{experimentId}/insights/data-quality")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<DataQualityResponse> getDataQuality(
                                                              @Parameter(description = "Experiment ID")
                                                              @PathVariable UUID experimentId) {
        return ResponseEntity.ok(dataQualityService.getDataQuality(experimentId));
    }

    @Operation(summary = "Available segmentation keys",
            description = "Returns distinct property keys found in event properties for the experiment")
    @ApiResponse(responseCode = "200", description = "List of property keys")
    @GetMapping("/{experimentId}/insights/segments/keys")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<List<String>> getSegmentKeys(
                                                       @Parameter(description = "Experiment ID")
                                                       @PathVariable UUID experimentId) {
        return ResponseEntity.ok(segmentationService.getAvailableKeys(experimentId));
    }

    @Operation(summary = "Segmented report",
            description = "Breaks down metrics by event property (e.g. country, platform)")
    @ApiResponse(responseCode = "200", description = "Segmented report")
    @ApiResponse(responseCode = "404", description = "Experiment not found")
    @GetMapping("/{experimentId}/insights/segments")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<SegmentedReportResponse> getSegmentedReport(
                                                                      @Parameter(description = "Experiment ID")
                                                                      @PathVariable UUID experimentId,
                                                                      @Parameter(description = "Property key to segment by",
                                                                              example = "country")
                                                                      @RequestParam String key,
                                                                      @Parameter(description = "Start (ISO-8601)")
                                                                      @RequestParam(required = false)
                                                                      @DateTimeFormat(
                                                                              iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                                                      @Parameter(description = "End (ISO-8601)")
                                                                      @RequestParam(required = false)
                                                                      @DateTimeFormat(
                                                                              iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ResponseEntity.ok(segmentationService.getSegmentedReport(experimentId, key, from, to));
    }

    @Operation(summary = "Export report as CSV",
            description = "Downloads experiment report in CSV format")
    @ApiResponse(responseCode = "200", description = "CSV file")
    @ApiResponse(responseCode = "404", description = "Experiment not found")
    @GetMapping("/{experimentId}/report/export")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<byte[]> exportReport(
                                               @Parameter(description = "Experiment ID") @PathVariable UUID experimentId,
                                               @Parameter(description = "Start (ISO-8601)")
                                               @RequestParam(required = false)
                                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                               @Parameter(description = "End (ISO-8601)")
                                               @RequestParam(required = false)
                                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        String csv = exportService.exportReportCsv(experimentId, from, to);
        byte[] content = csv.getBytes(java.nio.charset.StandardCharsets.UTF_8);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"report-" + experimentId + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .contentLength(content.length)
                .body(content);
    }

    public record ShareRequest(
                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {}

    @Operation(summary = "Create shareable report link",
            description = "Generates a permanent token-based link to an experiment report accessible without authentication")
    @ApiResponse(responseCode = "201", description = "Share link created")
    @ApiResponse(responseCode = "404", description = "Experiment not found")
    @PostMapping("/{experimentId}/report/share")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<ReportShareLinkResponse> createShareLink(
                                                                   @Parameter(description = "Experiment ID")
                                                                   @PathVariable UUID experimentId,
                                                                   @RequestBody(required = false) ShareRequest request,
                                                                   @AuthenticationPrincipal UserPrincipal principal) {
        Instant from = request != null
                ? request.from()
                : null;
        Instant to = request != null
                ? request.to()
                : null;
        ReportShareLinkResponse response = shareableLinkService.createLink(experimentId, from, to, principal.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
