package com.halcyon.platform.experiment.controller;

import com.halcyon.platform.experiment.dto.request.*;
import com.halcyon.platform.experiment.dto.response.ExperimentListResponse;
import com.halcyon.platform.experiment.dto.response.ExperimentResponse;
import com.halcyon.platform.experiment.dto.response.ExperimentVersionResponse;
import com.halcyon.platform.experiment.dto.response.GuardrailTriggerResponse;
import com.halcyon.platform.experiment.service.ExperimentLifecycleService;
import com.halcyon.platform.experiment.service.ExperimentService;
import com.halcyon.platform.iam.dto.request.PageRequest;
import com.halcyon.platform.iam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/experiments")
@RequiredArgsConstructor
@Tag(name = "Experiments", description = "Управление A/B-экспериментами")
public class ExperimentController {

    private final ExperimentService experimentService;
    private final ExperimentLifecycleService lifecycleService;

    @Operation(summary = "Создать эксперимент", description = "Создаёт новый эксперимент в статусе DRAFT")
    @ApiResponse(responseCode = "201", description = "Эксперимент создан")
    @ApiResponse(responseCode = "400", description = "Ошибка DSL")
    @ApiResponse(responseCode = "422", description = "Ошибка валидации")
    @ApiResponse(responseCode = "404", description = "Feature flag не найден")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER')")
    public ResponseEntity<ExperimentResponse> create(
                                                     @Valid @RequestBody CreateExperimentRequest request,
                                                     @AuthenticationPrincipal UserPrincipal principal) {
        ExperimentResponse response = experimentService.create(request, principal);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Получить эксперимент",
            description = "Возвращает полную информацию об эксперименте, включая варианты, метрики, guardrails и историю ревью")
    @ApiResponse(responseCode = "200", description = "Эксперимент найден")
    @ApiResponse(responseCode = "404", description = "Эксперимент не найден")
    @GetMapping("/{experimentId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'VIEWER', 'APPROVER')")
    public ResponseEntity<ExperimentResponse> getById(
                                                      @PathVariable UUID experimentId) {
        ExperimentResponse response = experimentService.getById(experimentId);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Список экспериментов", description = "Возвращает список с фильтрацией и пагинацией")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'VIEWER', 'APPROVER')")
    public ResponseEntity<ExperimentListResponse> getAll(
                                                         @Valid ExperimentSearchRequest searchRequest,
                                                         @Valid PageRequest pageRequest) {
        Pageable pageable = org.springframework.data.domain.PageRequest.of(
                pageRequest.getPage(), pageRequest.getSize(), Sort.by(Sort.Direction.DESC, "createdAt"));
        ExperimentListResponse response = experimentService.getAll(searchRequest, pageable);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{experimentId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER')")
    public ResponseEntity<ExperimentResponse> update(
                                                     @PathVariable UUID experimentId,
                                                     @Valid @RequestBody UpdateExperimentRequest request,
                                                     @AuthenticationPrincipal UserPrincipal principal) {
        ExperimentResponse response = experimentService.update(experimentId, request, principal);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{experimentId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER')")
    public ResponseEntity<Void> delete(@PathVariable UUID experimentId) {
        experimentService.delete(experimentId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{experimentId}/submit-review")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER')")
    public ResponseEntity<ExperimentResponse> submitForReview(
                                                              @PathVariable UUID experimentId,
                                                              @AuthenticationPrincipal UserPrincipal principal) {
        ExperimentResponse response = lifecycleService.submitForReview(experimentId, principal);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{experimentId}/review")
    @PreAuthorize("hasAnyRole('ADMIN', 'APPROVER')")
    public ResponseEntity<ExperimentResponse> review(
                                                     @PathVariable UUID experimentId,
                                                     @Valid @RequestBody ReviewRequest request,
                                                     @AuthenticationPrincipal UserPrincipal principal) {
        ExperimentResponse response = lifecycleService.review(experimentId, principal, request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{experimentId}/start")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER')")
    public ResponseEntity<ExperimentResponse> start(@PathVariable UUID experimentId) {
        ExperimentResponse response = lifecycleService.start(experimentId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{experimentId}/pause")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER')")
    public ResponseEntity<ExperimentResponse> pause(@PathVariable UUID experimentId) {
        ExperimentResponse response = lifecycleService.pause(experimentId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{experimentId}/resume")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER')")
    public ResponseEntity<ExperimentResponse> resume(@PathVariable UUID experimentId) {
        ExperimentResponse response = lifecycleService.resume(experimentId);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Откат к контрольному варианту",
            description = "Переводит эксперимент в статус ROLLBACK: все субъекты начинают получать контрольный вариант")
    @ApiResponse(responseCode = "200", description = "Эксперимент переведён в ROLLBACK")
    @PostMapping("/{experimentId}/rollback")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER')")
    public ResponseEntity<ExperimentResponse> rollback(@PathVariable UUID experimentId) {
        ExperimentResponse response = lifecycleService.rollbackToControl(experimentId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{experimentId}/complete")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER')")
    public ResponseEntity<ExperimentResponse> complete(
                                                       @PathVariable UUID experimentId,
                                                       @Valid @RequestBody CompleteExperimentRequest request) {
        ExperimentResponse response = lifecycleService.complete(experimentId, request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{experimentId}/archive")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER')")
    public ResponseEntity<ExperimentResponse> archive(@PathVariable UUID experimentId) {
        ExperimentResponse response = lifecycleService.archive(experimentId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{experimentId}/rework")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER')")
    public ResponseEntity<ExperimentResponse> rework(@PathVariable UUID experimentId) {
        ExperimentResponse response = lifecycleService.rework(experimentId);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "История версий эксперимента",
            description = "Возвращает снапшоты конфигурации по каждой версии")
    @GetMapping("/{experimentId}/versions")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'VIEWER', 'APPROVER')")
    public ResponseEntity<List<ExperimentVersionResponse>> getVersionHistory(
                                                                             @PathVariable UUID experimentId) {
        return ResponseEntity.ok(experimentService.getVersionHistory(experimentId));
    }

    @Operation(summary = "История срабатываний guardrails",
            description = "Возвращает все факты нарушения guardrail-порогов по эксперименту (от новых к старым)")
    @ApiResponse(responseCode = "200", description = "Список срабатываний")
    @ApiResponse(responseCode = "404", description = "Эксперимент не найден")
    @GetMapping("/{experimentId}/guardrail-triggers")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'VIEWER', 'APPROVER')")
    public ResponseEntity<List<GuardrailTriggerResponse>> getGuardrailTriggers(
                                                                               @PathVariable UUID experimentId) {
        return ResponseEntity.ok(experimentService.getGuardrailTriggers(experimentId));
    }
}
