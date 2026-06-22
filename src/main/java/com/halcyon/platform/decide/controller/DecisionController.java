package com.halcyon.platform.decide.controller;

import com.halcyon.platform.decide.dto.request.DecideRequest;
import com.halcyon.platform.decide.dto.response.DecideResponse;
import com.halcyon.platform.decide.service.DecisionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/decide")
@RequiredArgsConstructor
@Tag(name = "Runtime / Decide", description = "SDK-эндпоинт для получения решения о варианте для субъекта")
public class DecisionController {

    private final DecisionService decisionService;

    @Operation(
            summary = "Принять решение",
            description = "Возвращает назначенные варианты для субъекта по набору флагов. "
                    + "Вызывается SDK на стороне клиента. Идемпотентен: повторный вызов с теми же параметрами "
                    + "возвращает тот же вариант.")
    @ApiResponse(responseCode = "200", description = "Решения успешно получены")
    @ApiResponse(responseCode = "400", description = "Ошибка валидации запроса")
    @PostMapping
    public ResponseEntity<DecideResponse> decide(@Valid @RequestBody DecideRequest request) {
        DecideResponse response = decisionService.decide(request);
        return ResponseEntity.ok(response);
    }
}
