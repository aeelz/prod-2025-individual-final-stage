package com.halcyon.platform.insight.controller;

import com.halcyon.platform.insight.service.ShareableLinkService;
import com.halcyon.platform.report.dto.response.ExperimentReportResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/report")
@RequiredArgsConstructor
@Tag(name = "Shared Reports", description = "Public shareable report links")
public class SharedReportController {

    private final ShareableLinkService shareableLinkService;

    @Operation(summary = "Access shared report",
            description = "Returns experiment report by opaque share token — no authentication required")
    @ApiResponse(responseCode = "200", description = "Report")
    @ApiResponse(responseCode = "404", description = "Share link not found")
    @GetMapping("/shared/{token}")
    public ResponseEntity<ExperimentReportResponse> getSharedReport(
                                                                    @Parameter(description = "Share token")
                                                                    @PathVariable UUID token) {
        return ResponseEntity.ok(shareableLinkService.resolveReport(token));
    }
}
