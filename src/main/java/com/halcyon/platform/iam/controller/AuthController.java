package com.halcyon.platform.iam.controller;

import com.halcyon.platform.common.infrastructure.web.dto.ErrorResponse;
import com.halcyon.platform.iam.dto.request.LoginRequest;
import com.halcyon.platform.iam.dto.request.LogoutRequest;
import com.halcyon.platform.iam.dto.request.RefreshRequest;
import com.halcyon.platform.iam.dto.response.TokenResponse;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Аутентификация: вход, выход, обновление токенов")
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "Вход в систему", description = "Принимает email и пароль, возвращает access и refresh токены")
    @ApiResponse(responseCode = "200",
            description = "Успешный вход",
            content = @Content(schema = @Schema(implementation = TokenResponse.class)))
    @ApiResponse(responseCode = "401",
            description = "Неверный email или пароль, либо аккаунт не активирован",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422",
            description = "Ошибка валидации полей",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        TokenResponse response = authService.login(request.email(), request.password());
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Обновление токенов",
            description = "Принимает действующий refresh-токен, возвращает новую пару. Старый refresh-токен отзывается")
    @ApiResponse(responseCode = "200",
            description = "Токены успешно обновлены",
            content = @Content(schema = @Schema(implementation = TokenResponse.class)))
    @ApiResponse(responseCode = "401",
            description = "Токен не найден, отозван или истёк",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422",
            description = "Ошибка валидации полей",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        TokenResponse response = authService.refresh(request.refreshToken());
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Выход из системы",
            description = "Отзывает переданный refresh-токен. Access-токен продолжает работать до истечения TTL")
    @ApiResponse(responseCode = "204", description = "Успешный выход")
    @ApiResponse(responseCode = "401",
            description = "Не передан или невалиден access-токен",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403",
            description = "Переданный refresh-токен принадлежит другому пользователю",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422",
            description = "Ошибка валидации полей",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
                                       @Valid @RequestBody LogoutRequest request,
                                       @AuthenticationPrincipal UserPrincipal currentUser) {
        authService.logout(request.refreshToken(), currentUser);
        return ResponseEntity.noContent().build();
    }
}
