package com.halcyon.platform.event.controller;

import com.halcyon.platform.event.dto.request.CreateEventTypeRequest;
import com.halcyon.platform.event.dto.request.UpdateEventTypeRequest;
import com.halcyon.platform.event.dto.response.EventTypeListResponse;
import com.halcyon.platform.event.dto.response.EventTypeResponse;
import com.halcyon.platform.event.service.EventTypeService;
import com.halcyon.platform.iam.dto.request.PageRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/event-types")
@RequiredArgsConstructor
@Tag(name = "Event Types", description = "Управление типами событий")
public class EventTypeController {

    private final EventTypeService eventTypeService;

    @Operation(summary = "Создать тип события")
    @ApiResponse(responseCode = "201", description = "Тип события создан")
    @ApiResponse(responseCode = "400", description = "Ошибка валидации")
    @ApiResponse(responseCode = "409", description = "Тип события с таким ключом уже существует")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN')")
    public ResponseEntity<EventTypeResponse> create(@Valid @RequestBody CreateEventTypeRequest request) {
        EventTypeResponse response = eventTypeService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Обновить тип события", description = "Частичное обновление — передаются только изменяемые поля")
    @ApiResponse(responseCode = "200", description = "Тип события обновлён")
    @ApiResponse(responseCode = "400", description = "Ошибка валидации")
    @ApiResponse(responseCode = "404", description = "Тип события не найден")
    @PatchMapping("/{eventKey}")
    @PreAuthorize("hasAnyRole('ADMIN')")
    public ResponseEntity<EventTypeResponse> update(
                                                    @Parameter(description = "Ключ типа события")
                                                    @PathVariable String eventKey,
                                                    @Valid @RequestBody UpdateEventTypeRequest request) {
        EventTypeResponse response = eventTypeService.update(eventKey, request);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Получить тип события по ключу")
    @ApiResponse(responseCode = "200", description = "Тип события найден")
    @ApiResponse(responseCode = "404", description = "Тип события не найден")
    @GetMapping("/{eventKey}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<EventTypeResponse> getByKey(
                                                      @Parameter(description = "Ключ типа события")
                                                      @PathVariable String eventKey) {
        EventTypeResponse response = eventTypeService.getByKey(eventKey);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Список типов событий")
    @ApiResponse(responseCode = "200", description = "Список получен")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'APPROVER', 'VIEWER')")
    public ResponseEntity<EventTypeListResponse> getAll(@Valid PageRequest pageRequest) {
        var pageable = org.springframework.data.domain.PageRequest.of(
                pageRequest.getPage(), pageRequest.getSize(), Sort.by(Sort.Direction.ASC, "eventKey"));

        EventTypeListResponse response = eventTypeService.getAll(pageable);
        return ResponseEntity.ok(response);
    }
}
