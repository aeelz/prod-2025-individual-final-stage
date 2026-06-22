package com.halcyon.platform.iam.controller;

import com.halcyon.platform.common.infrastructure.web.dto.ErrorResponse;
import com.halcyon.platform.iam.domain.model.InviteToken;
import com.halcyon.platform.iam.dto.request.AcceptInviteRequest;
import com.halcyon.platform.iam.dto.response.*;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.InviteService;
import com.halcyon.platform.iam.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping("/invites")
@RequiredArgsConstructor
@Tag(name = "Invites", description = "Управление invite-токенами.")
public class InviteController {

    private final InviteService inviteService;
    private final UserService userService;

    @Operation(summary = "Активация аккаунта по invite-токену",
            description = "Устанавливает пароль, активирует аккаунт и возвращает токены")
    @ApiResponse(responseCode = "200",
            description = "Аккаунт активирован, токены выданы",
            content = @Content(schema = @Schema(implementation = TokenResponse.class)))
    @ApiResponse(responseCode = "404",
            description = "Invite-токен не найден",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422",
            description = "Токен уже использован, истёк, либо ошибка валидации полей",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/accept")
    public ResponseEntity<TokenResponse> accept(
                                                @Valid @RequestBody AcceptInviteRequest request) {
        TokenResponse response = userService.acceptInvite(request.inviteToken(), request.password());
        return ResponseEntity.ok(response);
    }

    @Operation(
            summary = "Перевыпустить инвайт",
            description = "Отзывает текущий pending-инвайт и создаёт новый. Применимо только для неактивированных пользователей")
    @ApiResponse(responseCode = "201",
            description = "Новый инвайт создан",
            content = @Content(schema = @Schema(implementation = InviteResponse.class)))
    @ApiResponse(responseCode = "401",
            description = "Не передан или невалиден access-токен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403",
            description = "Недостаточно прав",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404",
            description = "Инвайт для данного пользователя не найден",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422",
            description = "Пользователь уже активен — перевыпуск невозможен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/{userId}/resend")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<InviteResponse> resendInvite(
                                                       @Parameter(description = "UUID пользователя",
                                                               example = "550e8400-e29b-41d4-a716-446655440000")
                                                       @PathVariable UUID userId,
                                                       @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(inviteService.resendInvite(userId, currentUser));
    }

    @Operation(
            summary = "Отозвать инвайт",
            description = "Удаляет pending-инвайт пользователя. Пользователь остаётся в системе, но не сможет активировать аккаунт до выпуска нового инвайта")
    @ApiResponse(responseCode = "204", description = "Инвайт отозван")
    @ApiResponse(responseCode = "401",
            description = "Не передан или невалиден access-токен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403",
            description = "Недостаточно прав",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404",
            description = "Активный инвайт для данного пользователя не найден",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> revokeInvite(
                                             @Parameter(description = "UUID пользователя",
                                                     example = "550e8400-e29b-41d4-a716-446655440000")
                                             @PathVariable UUID userId,
                                             @AuthenticationPrincipal UserPrincipal currentUser) {
        inviteService.revokeInvite(userId, currentUser);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Инвайт пользователя",
            description = "Возвращает последний invite-токен конкретного пользователя")
    @ApiResponse(responseCode = "200",
            description = "Данные инвайта",
            content = @Content(schema = @Schema(implementation = InviteInfoResponse.class)))
    @ApiResponse(responseCode = "401",
            description = "Не передан или невалиден access-токен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403",
            description = "Недостаточно прав",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404",
            description = "Инвайт для данного пользователя не найден",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<InviteInfoResponse> getInviteByUser(
                                                              @Parameter(description = "UUID пользователя",
                                                                      example = "550e8400-e29b-41d4-a716-446655440000")
                                                              @PathVariable UUID userId) {
        InviteInfoResponse response = inviteService.getInviteByUserId(userId);
        return ResponseEntity.ok(response);
    }

    @Operation(
            summary = "Список инвайтов",
            description = "Возвращает список invite-токенов. Опционально фильтруется по статусу. Сортировка по дате создания (новые первые)")
    @ApiResponse(responseCode = "200",
            description = "Список инвайтов",
            content = @Content(schema = @Schema(implementation = InviteListResponse.class)))
    @ApiResponse(responseCode = "400",
            description = "Передан невалидный статус",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "401",
            description = "Не передан или невалиден access-токен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403",
            description = "Недостаточно прав (требуется роль ADMIN)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<InviteListResponse> getAllInvites(
                                                            @Parameter(
                                                                    description = "Фильтр по статусу. Без параметра — все инвайты",
                                                                    schema = @Schema(implementation = InviteToken.Status.class))
                                                            @RequestParam(required = false) InviteToken.Status status,

                                                            @Valid com.halcyon.platform.iam.dto.request.PageRequest request) {
        Pageable pageable = PageRequest.of(
                request.getPage(),
                request.getSize(),
                Sort.by("createdAt").descending());

        InviteListResponse response = inviteService.getAllInvites(status, pageable);
        return ResponseEntity.ok(response);
    }

    @Operation(
            summary = "История инвайтов пользователя",
            description = "Все инвайты пользователя в хронологическом порядке (новые первые)")
    @ApiResponse(responseCode = "200",
            description = "История инвайтов",
            content = @Content(schema = @Schema(implementation = InviteHistoryResponse.class)))
    @ApiResponse(responseCode = "401", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404",
            description = "Ни одного инвайта для пользователя не найдено",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/{userId}/history")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<InviteHistoryResponse> getUserInviteHistory(
                                                                      @Parameter(description = "UUID пользователя",
                                                                              example = "550e8400-e29b-41d4-a716-446655440000")
                                                                      @PathVariable UUID userId) {
        InviteHistoryResponse response = inviteService.getInviteHistoryByUserId(userId);
        return ResponseEntity.ok(response);
    }
}
