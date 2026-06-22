package com.halcyon.platform.iam.controller;

import com.halcyon.platform.common.infrastructure.web.dto.ErrorResponse;
import com.halcyon.platform.iam.dto.request.CreateUserRequest;
import com.halcyon.platform.iam.dto.request.PageRequest;
import com.halcyon.platform.iam.dto.response.InviteResponse;
import com.halcyon.platform.iam.dto.response.UserListResponse;
import com.halcyon.platform.iam.dto.response.UserResponse;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Users", description = "Управление пользователями.")
public class UserController {

    private final UserService userService;

    @Operation(summary = "Создать пользователя",
            description = "Создаёт неактивного пользователя и возвращает invite-токен для активации. Только Admin")
    @ApiResponse(responseCode = "201",
            description = "Пользователь создан, invite-токен выдан",
            content = @Content(schema = @Schema(implementation = InviteResponse.class)))
    @ApiResponse(responseCode = "401",
            description = "Не передан или невалиден access-токен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403",
            description = "Недостаточно прав",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "409",
            description = "Email уже зарегистрирован",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422",
            description = "Ошибка валидации полей",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<InviteResponse> createUser(
                                                     @Valid @RequestBody CreateUserRequest request,
                                                     @AuthenticationPrincipal UserPrincipal currentUser) {
        InviteResponse response = userService.createUser(request, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Пользователь по ID", description = "Возвращает детали пользователя по UUID. Только Admin")
    @ApiResponse(responseCode = "200",
            description = "Данные пользователя",
            content = @Content(schema = @Schema(implementation = UserResponse.class)))
    @ApiResponse(responseCode = "401",
            description = "Не передан или невалиден access-токен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403",
            description = "Недостаточно прав",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404",
            description = "Пользователь не найден",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> getUserById(@PathVariable UUID id) {
        return ResponseEntity.ok(userService.getUserById(id));
    }

    @Operation(summary = "Текущий пользователь",
            description = "Возвращает профиль аутентифицированного пользователя. Доступен любой роли")
    @ApiResponse(responseCode = "200",
            description = "Профиль текущего пользователя",
            content = @Content(schema = @Schema(implementation = UserResponse.class)))
    @ApiResponse(responseCode = "401",
            description = "Не передан или невалиден access-токен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/me")
    public ResponseEntity<UserResponse> getCurrentUser(
                                                       @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(userService.getCurrentUser(currentUser));
    }

    @Operation(summary = "Список пользователей",
            description = "Возвращает постраничный список всех пользователей системы. Только Admin")
    @ApiResponse(responseCode = "200",
            description = "Список пользователей",
            content = @Content(schema = @Schema(implementation = UserListResponse.class)))
    @ApiResponse(responseCode = "400",
            description = "Невалидные параметры пагинации",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "401",
            description = "Не передан или невалиден access-токен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403",
            description = "Недостаточно прав (требуется роль ADMIN)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserListResponse> getAllUsers(
                                                        @Valid PageRequest request) {
        Pageable pageable = org.springframework.data.domain.PageRequest.of(
                request.getPage(),
                request.getSize(),
                Sort.by("createdAt").descending());

        return ResponseEntity.ok(userService.getAllUsers(pageable));
    }

    @Operation(summary = "Обновить пользователя", description = "Полная замена данных: ФИО, email и роль. Только Admin.")
    @ApiResponse(responseCode = "200",
            description = "Данные пользователя обновлены",
            content = @Content(schema = @Schema(implementation = UserResponse.class)))
    @ApiResponse(responseCode = "401",
            description = "Не передан или невалиден access-токен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403",
            description = "Недостаточно прав",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404",
            description = "Пользователь не найден",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "409",
            description = "Новый email уже занят другим пользователем",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422",
            description = "Ошибка валидации полей",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> updateUser(
                                                   @PathVariable UUID userId,
                                                   @Valid @RequestBody CreateUserRequest request,
                                                   @AuthenticationPrincipal UserPrincipal currentUser) {
        UserResponse response = userService.updateUser(request, userId, currentUser);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Активировать пользователя",
            description = "Реактивирует деактивированного пользователя. Только Admin. Нельзя активировать себя")
    @ApiResponse(responseCode = "200",
            description = "Пользователь активирован",
            content = @Content(schema = @Schema(implementation = UserResponse.class)))
    @ApiResponse(responseCode = "401",
            description = "Не передан или невалиден access-токен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403",
            description = "Недостаточно прав или попытка изменить себя",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404",
            description = "Пользователь не найден",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422",
            description = "Пользователь уже активен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/{userId}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> activateUser(
                                                     @PathVariable UUID userId,
                                                     @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(userService.activate(userId, currentUser));
    }

    @Operation(summary = "Деактивировать пользователя",
            description = "Деактивирует пользователя и отзывает все его refresh-токены. Только Admin. Нельзя деактивировать себя")
    @ApiResponse(responseCode = "204", description = "Пользователь деактивирован")
    @ApiResponse(responseCode = "401",
            description = "Не передан или невалиден access-токен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403",
            description = "Недостаточно прав или попытка деактивировать себя",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404",
            description = "Пользователь не найден",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422",
            description = "Пользователь уже деактивирован",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deactivateUser(
                                               @PathVariable UUID userId,
                                               @AuthenticationPrincipal UserPrincipal currentUser) {
        userService.deactivate(userId, currentUser);
        return ResponseEntity.noContent().build();
    }
}
