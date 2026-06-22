package com.halcyon.platform.experiment.controller;

import com.halcyon.platform.experiment.dto.request.UpsertApproverGroupRequest;
import com.halcyon.platform.experiment.dto.response.ApproverGroupResponse;
import com.halcyon.platform.experiment.service.ApproverGroupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/approver-groups")
@RequiredArgsConstructor
@Tag(name = "Approver Groups", description = "Управление группами апруверов для экспериментаторов")
public class ApproverGroupController {

    private final ApproverGroupService approverGroupService;

    @Operation(
            summary = "Создать или обновить группу апруверов",
            description = "Создаёт или полностью заменяет группу апруверов для экспериментатора. "
                    + "minApprovals не может превышать количество участников.")
    @PutMapping("/{experimenterId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApproverGroupResponse> upsert(
                                                        @PathVariable UUID experimenterId,
                                                        @Valid @RequestBody UpsertApproverGroupRequest request) {
        ApproverGroupResponse response = approverGroupService.upsert(experimenterId, request);
        return ResponseEntity.ok(response);
    }

    @Operation(
            summary = "Получить группу апруверов",
            description = "Возвращает группу апруверов для указанного экспериментатора.")
    @GetMapping("/{experimenterId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'APPROVER')")
    public ResponseEntity<ApproverGroupResponse> get(@PathVariable UUID experimenterId) {
        ApproverGroupResponse response = approverGroupService.getByExperimenterId(experimenterId);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Удалить группу апруверов")
    @DeleteMapping("/{experimenterId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable UUID experimenterId) {
        approverGroupService.delete(experimenterId);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Добавить участника в группу",
            description = "Добавляет пользователя в группу апруверов экспериментатора.")
    @PostMapping("/{experimenterId}/members/{memberId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApproverGroupResponse> addMember(
                                                           @PathVariable UUID experimenterId,
                                                           @PathVariable UUID memberId) {
        ApproverGroupResponse response = approverGroupService.addMember(experimenterId, memberId);
        return ResponseEntity.ok(response);
    }

    @Operation(
            summary = "Удалить участника из группы",
            description = "Удаляет пользователя из группы апруверов. Нельзя удалить, если это нарушит минимальное количество апруверов.")
    @DeleteMapping("/{experimenterId}/members/{memberId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApproverGroupResponse> removeMember(
                                                              @PathVariable UUID experimenterId,
                                                              @PathVariable UUID memberId) {
        return ResponseEntity.ok(approverGroupService.removeMember(experimenterId, memberId));
    }
}
