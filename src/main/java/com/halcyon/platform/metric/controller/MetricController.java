package com.halcyon.platform.metric.controller;

import com.halcyon.platform.iam.dto.request.PageRequest;
import com.halcyon.platform.metric.dto.request.CreateMetricRequest;
import com.halcyon.platform.metric.dto.request.UpdateMetricRequest;
import com.halcyon.platform.metric.dto.response.MetricListResponse;
import com.halcyon.platform.metric.dto.response.MetricResponse;
import com.halcyon.platform.metric.service.MetricDefinitionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/metrics")
@RequiredArgsConstructor
@Tag(name = "Metrics", description = "Управление определениями метрик")
public class MetricController {

    private final MetricDefinitionService metricService;

    @Operation(summary = "Создать определение метрики")
    @ApiResponse(responseCode = "201", description = "Метрика создана")
    @ApiResponse(responseCode = "400", description = "Ошибка валидации")
    @ApiResponse(responseCode = "409", description = "Метрика с таким ключом уже существует")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN')")
    public ResponseEntity<MetricResponse> create(@Valid @RequestBody CreateMetricRequest request) {
        MetricResponse response = metricService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Обновить определение метрики", description = "Частичное обновление — передаются только изменяемые поля")
    @ApiResponse(responseCode = "200", description = "Метрика обновлена")
    @ApiResponse(responseCode = "400", description = "Ошибка валидации")
    @ApiResponse(responseCode = "404", description = "Метрика не найдена")
    @PatchMapping("/{metricKey}")
    @PreAuthorize("hasAnyRole('ADMIN')")
    public ResponseEntity<MetricResponse> update(
                                                 @Parameter(description = "Ключ метрики")
                                                 @PathVariable String metricKey,
                                                 @Valid @RequestBody UpdateMetricRequest request) {
        MetricResponse response = metricService.update(metricKey, request);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Получить метрику по ключу")
    @ApiResponse(responseCode = "200", description = "Метрика найдена")
    @ApiResponse(responseCode = "404", description = "Метрика не найдена")
    @GetMapping("/{metricKey}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<MetricResponse> getByKey(
                                                   @Parameter(description = "Ключ метрики")
                                                   @PathVariable String metricKey) {
        MetricResponse response = metricService.getByMetricKey(metricKey);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Список метрик")
    @ApiResponse(responseCode = "200", description = "Список получен")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<MetricListResponse> getAll(@Valid PageRequest pageRequest) {
        Pageable pageable = org.springframework.data.domain.PageRequest.of(
                pageRequest.getPage(), pageRequest.getSize(), Sort.by(Sort.Direction.DESC, "createdAt"));
        MetricListResponse response = metricService.getAll(pageable);
        return ResponseEntity.ok(response);
    }
}
