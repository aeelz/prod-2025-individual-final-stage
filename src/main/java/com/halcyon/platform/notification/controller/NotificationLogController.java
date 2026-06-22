package com.halcyon.platform.notification.controller;

import com.halcyon.platform.iam.dto.request.PageRequest;
import com.halcyon.platform.notification.dto.response.NotificationLogListResponse;
import com.halcyon.platform.notification.service.NotificationLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@Tag(name = "Notification Log", description = "View notification history")
public class NotificationLogController {

    private final NotificationLogService logService;

    @Operation(summary = "Get notification history")
    @ApiResponse(responseCode = "200", description = "History returned")
    @GetMapping("/notifications/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<NotificationLogListResponse> getHistory(@Valid PageRequest pageRequest) {
        var pageable = org.springframework.data.domain.PageRequest.of(
                pageRequest.getPage(), pageRequest.getSize());
        NotificationLogListResponse response = logService.getHistory(pageable);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Get notification history for an experiment")
    @ApiResponse(responseCode = "200", description = "History returned")
    @GetMapping("/experiments/{experimentId}/notifications")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<NotificationLogListResponse> getByExperiment(
                                                                       @PathVariable UUID experimentId,
                                                                       @Valid PageRequest pageRequest) {
        var pageable = org.springframework.data.domain.PageRequest.of(
                pageRequest.getPage(), pageRequest.getSize());
        NotificationLogListResponse response = logService.getByExperimentId(experimentId, pageable);
        return ResponseEntity.ok(response);
    }
}
