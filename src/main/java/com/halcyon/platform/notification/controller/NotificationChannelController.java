package com.halcyon.platform.notification.controller;

import com.halcyon.platform.notification.dto.request.CreateNotificationChannelRequest;
import com.halcyon.platform.notification.dto.request.UpdateNotificationChannelRequest;
import com.halcyon.platform.notification.dto.response.NotificationChannelResponse;
import com.halcyon.platform.notification.service.NotificationChannelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/notification-channels")
@RequiredArgsConstructor
@Tag(name = "Notification Channels", description = "Manage notification channels")
public class NotificationChannelController {

    private final NotificationChannelService channelService;

    @Operation(summary = "Create a notification channel")
    @ApiResponse(responseCode = "201", description = "Channel created")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<NotificationChannelResponse> create(
                                                              @Valid @RequestBody CreateNotificationChannelRequest request) {
        NotificationChannelResponse response = channelService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Update a notification channel")
    @ApiResponse(responseCode = "200", description = "Channel updated")
    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<NotificationChannelResponse> update(
                                                              @PathVariable UUID id,
                                                              @Valid @RequestBody UpdateNotificationChannelRequest request) {
        NotificationChannelResponse response = channelService.update(id, request);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Get a notification channel by ID")
    @ApiResponse(responseCode = "200", description = "Channel found")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<NotificationChannelResponse> getById(@PathVariable UUID id) {
        NotificationChannelResponse response = channelService.getById(id);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "List all notification channels")
    @ApiResponse(responseCode = "200", description = "Channels listed")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<List<NotificationChannelResponse>> getAll() {
        List<NotificationChannelResponse> response = channelService.getAll();
        return ResponseEntity.ok(response);
    }
}
