package com.halcyon.platform.iam.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.dto.request.LoginRequest;
import com.halcyon.platform.iam.dto.request.LogoutRequest;
import com.halcyon.platform.iam.dto.request.RefreshRequest;
import com.halcyon.platform.iam.dto.response.TokenResponse;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.AuthService;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@DisplayName("AuthController")
class AuthControllerTest {

    private AuthService authService;
    private AuthController controller;

    private final TokenResponse tokenResponse = new TokenResponse("access", "refresh");

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        controller = new AuthController(authService);
    }

    @Test
    @DisplayName("login → делегирует authService.login и возвращает 200")
    void login_delegates() {
        when(authService.login("u@test.com", "pass")).thenReturn(tokenResponse);

        ResponseEntity<TokenResponse> response = controller.login(new LoginRequest("u@test.com", "pass"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(tokenResponse);
        verify(authService).login("u@test.com", "pass");
    }

    @Test
    @DisplayName("refresh → делегирует authService.refresh и возвращает 200")
    void refresh_delegates() {
        when(authService.refresh("refresh-tok")).thenReturn(tokenResponse);

        ResponseEntity<TokenResponse> response = controller.refresh(new RefreshRequest("refresh-tok"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(tokenResponse);
        verify(authService).refresh("refresh-tok");
    }

    @Test
    @DisplayName("logout → делегирует authService.logout и возвращает 204")
    void logout_delegates() {
        UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "u@test.com", User.Role.EXPERIMENTER);

        ResponseEntity<Void> response = controller.logout(new LogoutRequest("refresh-tok"), principal);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(authService).logout("refresh-tok", principal);
    }
}
