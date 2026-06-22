package com.halcyon.platform.flag.controller;

import com.halcyon.platform.flag.dto.request.CreateFeatureFlagRequest;
import com.halcyon.platform.flag.dto.request.UpdateFeatureFlagRequest;
import com.halcyon.platform.flag.dto.response.FeatureFlagListResponse;
import com.halcyon.platform.flag.dto.response.FeatureFlagResponse;
import com.halcyon.platform.flag.service.FeatureFlagService;
import com.halcyon.platform.iam.dto.request.PageRequest;
import com.halcyon.platform.iam.security.UserPrincipal;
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
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/flags")
@RequiredArgsConstructor
@Tag(name = "Feature Flags", description = "Управление feature flags")
public class FeatureFlagController {

    private final FeatureFlagService featureFlagService;

    @Operation(summary = "Создать флаг")
    @ApiResponse(responseCode = "201", description = "Флаг создан")
    @ApiResponse(responseCode = "422", description = "Ошибка валидации")
    @ApiResponse(responseCode = "409", description = "Флаг с таким ключом уже существует")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER')")
    public ResponseEntity<FeatureFlagResponse> create(
                                                      @Valid @RequestBody CreateFeatureFlagRequest request,
                                                      @AuthenticationPrincipal UserPrincipal principal) {
        FeatureFlagResponse response = featureFlagService.create(request, principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Получить флаг по ключу")
    @ApiResponse(responseCode = "200", description = "Флаг получен")
    @ApiResponse(responseCode = "404", description = "Флаг не найден")
    @GetMapping("/{flagKey}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'VIEWER')")
    public ResponseEntity<FeatureFlagResponse> getByKey(
                                                        @PathVariable String flagKey) {
        FeatureFlagResponse response = featureFlagService.getByKey(flagKey);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Список флагов")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'EXPERIMENTER', 'VIEWER')")
    public ResponseEntity<FeatureFlagListResponse> getAll(
                                                          @Parameter(description = "Текст для поиска по ключу и описанию")
                                                          @RequestParam(required = false) String search,
                                                          @Valid PageRequest request) {
        Pageable pageable = org.springframework.data.domain.PageRequest.of(
                request.getPage(),
                request.getSize(),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        FeatureFlagListResponse response = featureFlagService.getAll(search, pageable);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Обновить значение по умолчанию")
    @ApiResponse(responseCode = "200", description = "Флаг обновлён")
    @ApiResponse(responseCode = "422", description = "Значение не соответствует типу флага")
    @ApiResponse(responseCode = "404", description = "Флаг не найден")
    @PatchMapping("/{flagKey}")
    public ResponseEntity<FeatureFlagResponse> update(
                                                      @PathVariable String flagKey,
                                                      @Valid @RequestBody UpdateFeatureFlagRequest request) {
        FeatureFlagResponse response = featureFlagService.updateDefaultValue(flagKey, request);
        return ResponseEntity.ok(response);
    }
}
