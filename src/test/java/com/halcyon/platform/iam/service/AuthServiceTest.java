package com.halcyon.platform.iam.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.halcyon.platform.common.infrastructure.web.exception.AuthException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.ForbiddenException;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.iam.config.JwtProperties;
import com.halcyon.platform.iam.domain.model.RefreshToken;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.domain.repository.RefreshTokenRepository;
import com.halcyon.platform.iam.domain.repository.UserRepository;
import com.halcyon.platform.iam.dto.response.TokenResponse;
import com.halcyon.platform.iam.mapper.UserMapper;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.util.HashUtil;
import com.halcyon.platform.iam.util.JwtUtil;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

@DisplayName("AuthService")
class AuthServiceTest {

    private UserRepository userRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private PasswordEncoder passwordEncoder;
    private AuthService service;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        JwtUtil jwtUtil = mock(JwtUtil.class);
        JwtProperties jwtProperties = mock(JwtProperties.class);
        UserMapper userMapper = mock(UserMapper.class);

        when(jwtProperties.getRefreshTokenTtl()).thenReturn(Duration.ofDays(7));
        when(jwtUtil.generateAccessToken(any())).thenReturn("access-token");
        when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userMapper.toTokenResponse(any())).thenReturn(new TokenResponse("access-token", "refresh-token"));

        service = new AuthService(
                userRepository, refreshTokenRepository, passwordEncoder, jwtUtil, jwtProperties, userMapper);
    }

    private User activeUser() {
        return User.builder()
                .id(userId)
                .email("user@test.com")
                .passwordHash("hashed")
                .role(User.Role.EXPERIMENTER)
                .active(true)
                .build();
    }

    private User buildInactiveUser() {
        return User.builder()
                .id(userId)
                .email("user@test.com")
                .passwordHash("hashed")
                .role(User.Role.EXPERIMENTER)
                .active(false)
                .build();
    }

    @Nested
    @DisplayName("login")
    class Login {

        @Test
        @DisplayName("успешный логин → TokenResponse")
        void success() {
            User user = activeUser();
            when(userRepository.findByEmail("user@test.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("password", "hashed")).thenReturn(true);

            TokenResponse response = service.login("user@test.com", "password");

            assertThat(response).isNotNull();
            verify(refreshTokenRepository).save(any(RefreshToken.class));
        }

        @Test
        @DisplayName("пользователь не найден → INVALID_CREDENTIALS")
        void userNotFound() {
            when(userRepository.findByEmail("x@x.com")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.login("x@x.com", "pass"))
                    .isInstanceOf(AuthException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        }

        @Test
        @DisplayName("неверный пароль → INVALID_CREDENTIALS")
        void wrongPassword() {
            User user = activeUser();
            when(userRepository.findByEmail("user@test.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

            assertThatThrownBy(() -> service.login("user@test.com", "wrong"))
                    .isInstanceOf(AuthException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        }

        @Test
        @DisplayName("аккаунт неактивен → ACCOUNT_NOT_ACTIVE")
        void inactiveAccount() {
            User user = buildInactiveUser();
            when(userRepository.findByEmail("user@test.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("pass", "hashed")).thenReturn(true);

            assertThatThrownBy(() -> service.login("user@test.com", "pass"))
                    .isInstanceOf(AuthException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ACCOUNT_NOT_ACTIVE);
        }
    }

    @Nested
    @DisplayName("loginDirectly")
    class LoginDirectly {

        @Test
        @DisplayName("автологин → возвращает TokenResponse и сохраняет refresh token")
        void success() {
            User user = activeUser();

            TokenResponse response = service.loginDirectly(user);

            assertThat(response).isNotNull();
            verify(refreshTokenRepository).save(any(RefreshToken.class));
        }
    }

    @Nested
    @DisplayName("refresh")
    class Refresh {

        private RefreshToken validRefreshToken(User user) {
            return RefreshToken.builder()
                    .id(UUID.randomUUID())
                    .user(user)
                    .tokenHash("hash")
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .build();
        }

        @Test
        @DisplayName("успех → новый TokenResponse, старый токен отозван")
        void success() {
            User user = activeUser();
            String rawToken = "raw-refresh-token";
            RefreshToken rt = validRefreshToken(user);

            when(refreshTokenRepository.findByTokenHash(HashUtil.sha256(rawToken))).thenReturn(Optional.of(rt));
            when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            TokenResponse response = service.refresh(rawToken);

            assertThat(response).isNotNull();
            assertThat(rt.isRevoked()).isTrue();
        }

        @Test
        @DisplayName("токен не найден → REFRESH_TOKEN_NOT_FOUND")
        void notFound() {
            String rawToken = "missing-token";
            when(refreshTokenRepository.findByTokenHash(HashUtil.sha256(rawToken))).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.refresh(rawToken))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.REFRESH_TOKEN_NOT_FOUND);
        }

        @Test
        @DisplayName("токен отозван → TOKEN_REVOKED")
        void revoked() {
            User user = activeUser();
            String rawToken = "revoked-token";
            RefreshToken rt = RefreshToken.builder()
                    .user(user)
                    .tokenHash("h")
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .revoked(true)
                    .build();
            when(refreshTokenRepository.findByTokenHash(HashUtil.sha256(rawToken))).thenReturn(Optional.of(rt));

            assertThatThrownBy(() -> service.refresh(rawToken))
                    .isInstanceOf(AuthException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.TOKEN_REVOKED);
        }

        @Test
        @DisplayName("токен истёк → TOKEN_EXPIRED")
        void expired() {
            User user = activeUser();
            String rawToken = "expired-token";
            RefreshToken rt = RefreshToken.builder()
                    .user(user)
                    .tokenHash("h")
                    .expiresAt(Instant.now().minusSeconds(60))
                    .build();
            when(refreshTokenRepository.findByTokenHash(HashUtil.sha256(rawToken))).thenReturn(Optional.of(rt));

            assertThatThrownBy(() -> service.refresh(rawToken))
                    .isInstanceOf(AuthException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.TOKEN_EXPIRED);
        }

        @Test
        @DisplayName("пользователь неактивен → ACCOUNT_NOT_ACTIVE")
        void inactiveUserAccount() {
            User inactive = buildInactiveUser();
            String rawToken = "inactive-user-token";
            RefreshToken rt = RefreshToken.builder()
                    .user(inactive)
                    .tokenHash("h")
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .build();
            when(refreshTokenRepository.findByTokenHash(HashUtil.sha256(rawToken))).thenReturn(Optional.of(rt));

            assertThatThrownBy(() -> service.refresh(rawToken))
                    .isInstanceOf(AuthException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ACCOUNT_NOT_ACTIVE);
        }
    }

    @Nested
    @DisplayName("logout")
    class Logout {

        @Test
        @DisplayName("успех → токен отозван")
        void success() {
            User user = activeUser();
            String rawToken = "my-token";
            RefreshToken rt = RefreshToken.builder()
                    .user(user)
                    .tokenHash("h")
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .build();
            UserPrincipal principal = new UserPrincipal(userId, "user@test.com", User.Role.EXPERIMENTER);

            when(refreshTokenRepository.findByTokenHash(HashUtil.sha256(rawToken))).thenReturn(Optional.of(rt));
            when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            service.logout(rawToken, principal);

            assertThat(rt.isRevoked()).isTrue();
            verify(refreshTokenRepository).save(rt);
        }

        @Test
        @DisplayName("чужой токен → TOKEN_OWNER_MISMATCH")
        void wrongOwner() {
            User user = activeUser();
            String rawToken = "other-token";
            RefreshToken rt = RefreshToken.builder()
                    .user(user)
                    .tokenHash("h")
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .build();
            UserPrincipal other = new UserPrincipal(UUID.randomUUID(), "other@test.com", User.Role.EXPERIMENTER);

            when(refreshTokenRepository.findByTokenHash(HashUtil.sha256(rawToken))).thenReturn(Optional.of(rt));

            assertThatThrownBy(() -> service.logout(rawToken, other))
                    .isInstanceOf(ForbiddenException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.TOKEN_OWNER_MISMATCH);
        }

        @Test
        @DisplayName("токен не найден → REFRESH_TOKEN_NOT_FOUND")
        void notFound() {
            String rawToken = "missing";
            UserPrincipal principal = new UserPrincipal(userId, "u@t.com", User.Role.EXPERIMENTER);
            when(refreshTokenRepository.findByTokenHash(HashUtil.sha256(rawToken))).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.logout(rawToken, principal))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.REFRESH_TOKEN_NOT_FOUND);
        }

        @Test
        @DisplayName("токен отозван → TOKEN_REVOKED перед отзывом проверяется")
        void revokedToken_throwsBeforeRevoke() {
            User user = activeUser();
            String rawToken = "revoked-tok";
            RefreshToken rt = RefreshToken.builder()
                    .user(user)
                    .tokenHash("h")
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .revoked(true)
                    .build();
            UserPrincipal principal = new UserPrincipal(userId, "user@test.com", User.Role.EXPERIMENTER);

            when(refreshTokenRepository.findByTokenHash(HashUtil.sha256(rawToken))).thenReturn(Optional.of(rt));

            assertThatThrownBy(() -> service.logout(rawToken, principal))
                    .isInstanceOf(AuthException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.TOKEN_REVOKED);
        }
    }
}
