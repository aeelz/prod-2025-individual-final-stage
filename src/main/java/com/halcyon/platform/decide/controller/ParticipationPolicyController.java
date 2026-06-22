package com.halcyon.platform.decide.controller;

import com.halcyon.platform.decide.dto.request.UpsertParticipationPolicyRequest;
import com.halcyon.platform.decide.dto.response.ParticipationPolicyResponse;
import com.halcyon.platform.decide.service.ParticipationPolicyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/participation-policy")
@RequiredArgsConstructor
@Tag(name = "Participation Policy", description = "Управление глобальной политикой участия субъектов в экспериментах")
public class ParticipationPolicyController {

    private final ParticipationPolicyService policyService;

    @Operation(summary = "Получить текущую политику участия",
            description = "Возвращает глобальные настройки: максимум одновременных экспериментов и cooldown-паузу")
    @ApiResponse(responseCode = "200", description = "Политика возвращена")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'VIEWER', 'APPROVER')")
    public ResponseEntity<ParticipationPolicyResponse> get() {
        return ResponseEntity.ok(policyService.get());
    }

    @Operation(summary = "Обновить политику участия",
            description = "Полностью заменяет текущую глобальную политику. Изменения применяются к новым решениям (уже назначенные субъекты не затрагиваются)")
    @ApiResponse(responseCode = "200", description = "Политика обновлена")
    @ApiResponse(responseCode = "422", description = "Ошибка валидации")
    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ParticipationPolicyResponse> upsert(
                                                              @Valid @RequestBody UpsertParticipationPolicyRequest request) {
        return ResponseEntity.ok(policyService.upsert(request));
    }
}
