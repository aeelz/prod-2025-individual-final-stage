package com.halcyon.platform.iam.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ConflictException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.ForbiddenException;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.iam.config.AdminProperties;
import com.halcyon.platform.iam.domain.model.InviteToken;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.domain.repository.InviteTokenRepository;
import com.halcyon.platform.iam.domain.repository.RefreshTokenRepository;
import com.halcyon.platform.iam.domain.repository.UserRepository;
import com.halcyon.platform.iam.dto.request.CreateUserRequest;
import com.halcyon.platform.iam.dto.response.InviteResponse;
import com.halcyon.platform.iam.dto.response.TokenResponse;
import com.halcyon.platform.iam.dto.response.UserListResponse;
import com.halcyon.platform.iam.dto.response.UserResponse;
import com.halcyon.platform.iam.mapper.UserMapper;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.util.HashUtil;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

@DisplayName("UserService")
class UserServiceTest {

    private UserRepository userRepository;
    private InviteTokenRepository inviteTokenRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private AuthService authService;
    private InviteService inviteService;
    private PasswordEncoder passwordEncoder;
    private AdminProperties adminProperties;
    private UserMapper userMapper;
    private UserService service;

    private final UUID adminId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UserPrincipal adminPrincipal = new UserPrincipal(adminId, "admin@test.com", User.Role.ADMIN);

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        inviteTokenRepository = mock(InviteTokenRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        authService = mock(AuthService.class);
        inviteService = mock(InviteService.class);
        passwordEncoder = mock(PasswordEncoder.class);
        adminProperties = mock(AdminProperties.class);
        userMapper = mock(UserMapper.class);

        service = new UserService(
                userRepository,
                inviteTokenRepository,
                refreshTokenRepository,
                authService,
                inviteService,
                passwordEncoder,
                adminProperties,
                userMapper);
    }

    private User buildUser(UUID id, boolean active) {
        return User.builder()
                .id(id)
                .email("user@test.com")
                .fullName("Test User")
                .passwordHash("hash")
                .role(User.Role.EXPERIMENTER)
                .active(active)
                .build();
    }

    @Nested
    @DisplayName("bootstrapAdmin")
    class BootstrapAdmin {

        @Test
        @DisplayName("admin уже существует → пропускает создание")
        void adminAlreadyExists() {
            when(userRepository.existsByRole(User.Role.ADMIN)).thenReturn(true);

            service.bootstrapAdmin();

            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("admin не существует → создаёт и сохраняет")
        void adminDoesNotExist() {
            when(userRepository.existsByRole(User.Role.ADMIN)).thenReturn(false);
            when(adminProperties.getFullName()).thenReturn("Admin");
            when(adminProperties.getEmail()).thenReturn("admin@sys.com");
            when(adminProperties.getPassword()).thenReturn("secret");
            when(passwordEncoder.encode("secret")).thenReturn("hashed-secret");
            when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            service.bootstrapAdmin();

            verify(userRepository).save(any(User.class));
        }
    }

    @Nested
    @DisplayName("createUser")
    class CreateUser {

        @Test
        @DisplayName("email уже занят → EMAIL_ALREADY_REGISTERED")
        void duplicateEmail() {
            var request = new CreateUserRequest("John Doe", "john@test.com", "EXPERIMENTER");
            when(userRepository.existsByEmail("john@test.com")).thenReturn(true);

            assertThatThrownBy(() -> service.createUser(request, adminPrincipal))
                    .isInstanceOf(ConflictException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.EMAIL_ALREADY_REGISTERED);
        }

        @Test
        @DisplayName("успех → пользователь создан, invite сгенерирован")
        void success() {
            var request = new CreateUserRequest("John Doe", "john@test.com", "EXPERIMENTER");
            User admin = buildUser(adminId, true);
            User newUser = buildUser(UUID.randomUUID(), false);
            InviteResponse inviteResponse = new InviteResponse(newUser.getId(), "raw-token", "Save this token");

            when(userRepository.existsByEmail("john@test.com")).thenReturn(false);
            when(userRepository.findById(adminId)).thenReturn(Optional.of(admin));
            when(userMapper.toEntity(request)).thenReturn(newUser);
            when(userRepository.save(any())).thenReturn(newUser);
            when(inviteService.generateAndSaveInviteToken(any(), any())).thenReturn("raw-token");
            when(userMapper.toInviteResponse(any(), any())).thenReturn(inviteResponse);

            InviteResponse result = service.createUser(request, adminPrincipal);

            assertThat(result).isNotNull();
            verify(userRepository).save(newUser);
            verify(inviteService).generateAndSaveInviteToken(newUser, admin);
        }
    }

    @Nested
    @DisplayName("findById")
    class FindById {

        @Test
        @DisplayName("найден → возвращает User")
        void found() {
            User user = buildUser(userId, true);
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));

            User result = service.findById(userId);

            assertThat(result).isEqualTo(user);
        }

        @Test
        @DisplayName("не найден → USER_NOT_FOUND")
        void notFound() {
            when(userRepository.findById(userId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.findById(userId))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.USER_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("getUserById")
    class GetUserById {

        @Test
        @DisplayName("найден → возвращает UserResponse")
        void found() {
            User user = buildUser(userId, true);
            UserResponse response = new UserResponse(userId, "Test", "u@t.com", User.Role.EXPERIMENTER, true, null);

            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(userMapper.toUserResponse(user)).thenReturn(response);

            UserResponse result = service.getUserById(userId);

            assertThat(result).isEqualTo(response);
        }
    }

    @Nested
    @DisplayName("acceptInvite")
    class AcceptInvite {

        @Test
        @DisplayName("токен не найден → INVITE_TOKEN_NOT_FOUND")
        void tokenNotFound() {
            String rawToken = "unknown-token";
            String hash = HashUtil.sha256(rawToken);
            when(inviteTokenRepository.findByTokenHash(hash)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.acceptInvite(rawToken, "newpass"))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVITE_TOKEN_NOT_FOUND);
        }

        @Test
        @DisplayName("токен уже использован → INVITE_TOKEN_ALREADY_USED")
        void tokenAlreadyUsed() {
            String rawToken = "used-token";
            String hash = HashUtil.sha256(rawToken);
            User user = buildUser(userId, false);
            InviteToken invite = InviteToken.builder()
                    .status(InviteToken.Status.USED)
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .user(user)
                    .build();
            when(inviteTokenRepository.findByTokenHash(hash)).thenReturn(Optional.of(invite));

            assertThatThrownBy(() -> service.acceptInvite(rawToken, "pass"))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVITE_TOKEN_ALREADY_USED);
        }

        @Test
        @DisplayName("токен истёк → INVITE_TOKEN_EXPIRED")
        void tokenExpired() {
            String rawToken = "expired-token";
            String hash = HashUtil.sha256(rawToken);
            User user = buildUser(userId, false);
            InviteToken invite = InviteToken.builder()
                    .status(InviteToken.Status.PENDING)
                    .expiresAt(Instant.now().minusSeconds(60))
                    .user(user)
                    .build();
            when(inviteTokenRepository.findByTokenHash(hash)).thenReturn(Optional.of(invite));

            assertThatThrownBy(() -> service.acceptInvite(rawToken, "pass"))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVITE_TOKEN_EXPIRED);
        }

        @Test
        @DisplayName("успех → пользователь активирован, токен помечен USED, вернулся TokenResponse")
        void success() {
            String rawToken = "valid-token";
            String hash = HashUtil.sha256(rawToken);
            User user = buildUser(userId, false);
            InviteToken invite = InviteToken.builder()
                    .id(UUID.randomUUID())
                    .status(InviteToken.Status.PENDING)
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .user(user)
                    .build();
            TokenResponse tokenResponse = new TokenResponse("access", "refresh");

            when(inviteTokenRepository.findByTokenHash(hash)).thenReturn(Optional.of(invite));
            when(passwordEncoder.encode("newpass")).thenReturn("hashed-new");
            when(userRepository.save(any())).thenReturn(user);
            when(inviteTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(authService.loginDirectly(any())).thenReturn(tokenResponse);

            TokenResponse result = service.acceptInvite(rawToken, "newpass");

            assertThat(result).isEqualTo(tokenResponse);
            assertThat(user.isActive()).isTrue();
            assertThat(invite.getStatus()).isEqualTo(InviteToken.Status.USED);
            assertThat(invite.getUsedAt()).isNotNull();
        }
    }

    @Nested
    @DisplayName("updateUser")
    class UpdateUser {

        @Test
        @DisplayName("успех с тем же email → сохраняет без проверки дубликата")
        void sameEmail() {
            User user = buildUser(userId, true);
            var request = new CreateUserRequest("New Name", "user@test.com", "APPROVER");
            UserResponse response = new UserResponse(userId, "New Name", "user@test.com", User.Role.APPROVER, true, null);

            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(userRepository.save(any())).thenReturn(user);
            when(userMapper.toUserResponse(user)).thenReturn(response);

            UserResponse result = service.updateUser(request, userId, adminPrincipal);

            assertThat(result).isEqualTo(response);
            verify(userRepository, never()).existsByEmail(any());
        }

        @Test
        @DisplayName("новый email, который уже занят → EMAIL_ALREADY_REGISTERED")
        void newEmailConflict() {
            User user = buildUser(userId, true);
            var request = new CreateUserRequest("John", "other@test.com", "EXPERIMENTER");

            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(userRepository.existsByEmail("other@test.com")).thenReturn(true);

            assertThatThrownBy(() -> service.updateUser(request, userId, adminPrincipal))
                    .isInstanceOf(ConflictException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.EMAIL_ALREADY_REGISTERED);
        }

        @Test
        @DisplayName("новый email, свободный → обновляет пользователя")
        void newEmailFree() {
            User user = buildUser(userId, true);
            var request = new CreateUserRequest("John", "new@test.com", "APPROVER");
            UserResponse response = new UserResponse(userId, "John", "new@test.com", User.Role.APPROVER, true, null);

            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(userRepository.existsByEmail("new@test.com")).thenReturn(false);
            when(userRepository.save(any())).thenReturn(user);
            when(userMapper.toUserResponse(user)).thenReturn(response);

            UserResponse result = service.updateUser(request, userId, adminPrincipal);

            assertThat(result).isEqualTo(response);
            assertThat(user.getEmail()).isEqualTo("new@test.com");
        }
    }

    @Nested
    @DisplayName("activate")
    class Activate {

        @Test
        @DisplayName("попытка активировать себя → CANNOT_MODIFY_SELF")
        void activateSelf() {
            UserPrincipal self = new UserPrincipal(userId, "u@t.com", User.Role.ADMIN);

            assertThatThrownBy(() -> service.activate(userId, self))
                    .isInstanceOf(ForbiddenException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.CANNOT_MODIFY_SELF);
        }

        @Test
        @DisplayName("пользователь уже активен → USER_ALREADY_ACTIVE")
        void alreadyActive() {
            User user = buildUser(userId, true);
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> service.activate(userId, adminPrincipal))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.USER_ALREADY_ACTIVE);
        }

        @Test
        @DisplayName("успех → пользователь активирован")
        void success() {
            User user = buildUser(userId, false);
            UserResponse response = new UserResponse(userId, "Test", "u@t.com", User.Role.EXPERIMENTER, true, null);

            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(userRepository.save(any())).thenReturn(user);
            when(userMapper.toUserResponse(user)).thenReturn(response);

            UserResponse result = service.activate(userId, adminPrincipal);

            assertThat(result).isEqualTo(response);
            assertThat(user.isActive()).isTrue();
        }
    }

    @Nested
    @DisplayName("deactivate")
    class Deactivate {

        @Test
        @DisplayName("попытка деактивировать себя → CANNOT_MODIFY_SELF")
        void deactivateSelf() {
            UserPrincipal self = new UserPrincipal(userId, "u@t.com", User.Role.ADMIN);

            assertThatThrownBy(() -> service.deactivate(userId, self))
                    .isInstanceOf(ForbiddenException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.CANNOT_MODIFY_SELF);
        }

        @Test
        @DisplayName("пользователь уже неактивен → USER_ALREADY_INACTIVE")
        void alreadyInactive() {
            User user = buildUser(userId, false);
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> service.deactivate(userId, adminPrincipal))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.USER_ALREADY_INACTIVE);
        }

        @Test
        @DisplayName("успех → пользователь деактивирован, refresh tokens отозваны")
        void success() {
            User user = buildUser(userId, true);

            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(userRepository.save(any())).thenReturn(user);
            when(refreshTokenRepository.revokeAllByUserId(eq(userId), any())).thenReturn(2);

            service.deactivate(userId, adminPrincipal);

            assertThat(user.isActive()).isFalse();
            verify(refreshTokenRepository).revokeAllByUserId(eq(userId), any(Instant.class));
        }
    }

    @Nested
    @DisplayName("getAllUsers")
    class GetAllUsers {

        @Test
        @DisplayName("возвращает UserListResponse")
        void returnsList() {
            when(userRepository.findAll(any(org.springframework.data.domain.Pageable.class)))
                    .thenReturn(Page.empty());

            UserListResponse result = service.getAllUsers(PageRequest.of(0, 10));

            assertThat(result).isNotNull();
        }
    }

    @Nested
    @DisplayName("getCurrentUser")
    class GetCurrentUser {

        @Test
        @DisplayName("возвращает UserResponse для текущего principal")
        void returnsCurrent() {
            User user = buildUser(adminId, true);
            UserResponse response = new UserResponse(adminId, "Admin", "admin@test.com", User.Role.ADMIN, true, null);

            when(userRepository.findById(adminId)).thenReturn(Optional.of(user));
            when(userMapper.toUserResponse(user)).thenReturn(response);

            UserResponse result = service.getCurrentUser(adminPrincipal);

            assertThat(result).isEqualTo(response);
        }
    }
}
