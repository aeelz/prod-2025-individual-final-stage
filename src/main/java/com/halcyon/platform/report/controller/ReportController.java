package com.halcyon.platform.report.controller;

import com.halcyon.platform.report.dto.response.ExperimentReportResponse;
import com.halcyon.platform.report.dto.response.MetricTimeSeriesResponse;
import com.halcyon.platform.report.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/experiments")
@RequiredArgsConstructor
@Tag(name = "Reports", description = "Аналитические отчёты по экспериментам")
public class ReportController {

    private final ReportService reportService;

    @Operation(
            summary = "Отчёт по метрикам эксперимента",
            description = "Возвращает агрегированные значения метрик в разбивке по вариантам. "
                    + "Параметры from/to задают временное окно (ISO-8601). "
                    + "Если не указаны — используется [startedAt, now].")
    @ApiResponse(responseCode = "200", description = "Отчёт сформирован")
    @ApiResponse(responseCode = "404", description = "Эксперимент не найден")
    @GetMapping("/{experimentId}/report")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<ExperimentReportResponse> getReport(
                                                              @Parameter(description = "ID эксперимента")
                                                              @PathVariable UUID experimentId,
                                                              @Parameter(description = "Начало периода (ISO-8601)",
                                                                      example = "2025-01-01T00:00:00Z")
                                                              @RequestParam(required = false)
                                                              @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                                              @Parameter(description = "Конец периода (ISO-8601)",
                                                                      example = "2025-03-01T00:00:00Z")
                                                              @RequestParam(required = false)
                                                              @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        ExperimentReportResponse response = reportService.getReport(experimentId, from, to);
        return ResponseEntity.ok(response);
    }

    @Operation(
            summary = "Динамика метрик во времени",
            description = "Возвращает значения метрик в разбивке по вариантам и временным бакетам. "
                    + "Параметр granularity: 'day' (по умолчанию) или 'hour'. "
                    + "Атрибуция применяется согласно requiresExposure каждой метрики.")
    @ApiResponse(responseCode = "200", description = "Time-series сформирован")
    @ApiResponse(responseCode = "404", description = "Эксперимент не найден")
    @GetMapping("/{experimentId}/report/timeseries")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<MetricTimeSeriesResponse> getTimeSeries(
                                                                  @Parameter(description = "ID эксперимента")
                                                                  @PathVariable UUID experimentId,
                                                                  @Parameter(description = "Гранулярность: 'day' или 'hour'",
                                                                          example = "day")
                                                                  @RequestParam(defaultValue = "day") String granularity,
                                                                  @Parameter(description = "Начало периода (ISO-8601)")
                                                                  @RequestParam(required = false)
                                                                  @DateTimeFormat(
                                                                          iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                                                  @Parameter(description = "Конец периода (ISO-8601)")
                                                                  @RequestParam(required = false)
                                                                  @DateTimeFormat(
                                                                          iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ResponseEntity.ok(reportService.getTimeSeries(experimentId, granularity, from, to));
    }
}
