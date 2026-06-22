package com.halcyon.platform.notification.controller;

import com.halcyon.platform.notification.dto.request.CreateNotificationRuleRequest;
import com.halcyon.platform.notification.dto.request.UpdateNotificationRuleRequest;
import com.halcyon.platform.notification.dto.response.NotificationRuleResponse;
import com.halcyon.platform.notification.service.NotificationRuleService;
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
@RequestMapping("/notification-rules")
@RequiredArgsConstructor
@Tag(name = "Notification Rules", description = "Manage notification rules")
public class NotificationRuleController {

    private final NotificationRuleService ruleService;

    @Operation(summary = "Create a notification rule")
    @ApiResponse(responseCode = "201", description = "Rule created")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<NotificationRuleResponse> create(
                                                           @Valid @RequestBody CreateNotificationRuleRequest request) {
        NotificationRuleResponse response = ruleService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Update a notification rule")
    @ApiResponse(responseCode = "200", description = "Rule updated")
    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<NotificationRuleResponse> update(
                                                           @PathVariable UUID id,
                                                           @Valid @RequestBody UpdateNotificationRuleRequest request) {
        NotificationRuleResponse response = ruleService.update(id, request);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Get a notification rule by ID")
    @ApiResponse(responseCode = "200", description = "Rule found")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<NotificationRuleResponse> getById(@PathVariable UUID id) {
        NotificationRuleResponse response = ruleService.getById(id);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "List all notification rules")
    @ApiResponse(responseCode = "200", description = "Rules listed")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<List<NotificationRuleResponse>> getAll() {
        List<NotificationRuleResponse> response = ruleService.getAll();
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Delete a notification rule")
    @ApiResponse(responseCode = "204", description = "Rule deleted")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        ruleService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
