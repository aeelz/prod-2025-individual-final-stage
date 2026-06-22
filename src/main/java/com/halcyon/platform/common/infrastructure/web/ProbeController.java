package com.halcyon.platform.common.infrastructure.web;

import com.halcyon.platform.common.infrastructure.web.dto.HealthResponse;
import com.halcyon.platform.common.infrastructure.web.mapper.HealthMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.actuate.health.HealthComponent;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "System", description = "Эндпоинты для проверки работоспособности (Liveness/Readiness)")
@RequiredArgsConstructor
public class ProbeController {

    private final HealthEndpoint healthEndpoint;
    private final HealthMapper healthMapper;

    @Operation(summary = "Liveness Probe", description = "Возвращает 200 OK, если внутреннее состояние приложения валидно.")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = HealthResponse.class)))
    @ApiResponse(responseCode = "503",
            description = "Приложение перешло в состояние BROKEN",
            content = @Content(schema = @Schema(implementation = HealthResponse.class)))
    @GetMapping("/health")
    public ResponseEntity<HealthResponse> health() {
        HealthComponent health = healthEndpoint.healthForPath("liveness");
        return createResponseEntity(health);
    }

    @Operation(summary = "Readiness Probe", description = "Возвращает 200 OK, если доступны внешние зависимости (DB, Redis).")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = HealthResponse.class)))
    @ApiResponse(responseCode = "503",
            description = "Нет соединения с БД или Redis",
            content = @Content(schema = @Schema(implementation = HealthResponse.class)))
    @GetMapping("/ready")
    public ResponseEntity<HealthResponse> ready() {
        HealthComponent health = healthEndpoint.healthForPath("readiness");
        return createResponseEntity(health);
    }

    private ResponseEntity<HealthResponse> createResponseEntity(HealthComponent health) {
        HealthResponse response = healthMapper.toResponse(health);

        if (Status.UP.getCode().equals(response.getStatus())) {
            return ResponseEntity.ok(response);
        }

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(response);
    }
}
