package com.halcyon.platform.iam.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.iam.config.InviteProperties;
import com.halcyon.platform.iam.domain.model.InviteToken;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.domain.repository.InviteTokenRepository;
import com.halcyon.platform.iam.domain.repository.UserRepository;
import com.halcyon.platform.iam.dto.response.InviteHistoryResponse;
import com.halcyon.platform.iam.dto.response.InviteInfoResponse;
import com.halcyon.platform.iam.dto.response.InviteListResponse;
import com.halcyon.platform.iam.dto.response.InviteResponse;
import com.halcyon.platform.iam.dto.response.UserResponse;
import com.halcyon.platform.iam.mapper.UserMapper;
import com.halcyon.platform.iam.security.UserPrincipal;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@DisplayName("InviteService")
class InviteServiceTest {

    private InviteTokenRepository inviteTokenRepository;
    private UserRepository userRepository;
    private UserMapper userMapper;
    private InviteService service;

    private final UUID actorId = UUID.randomUUID();
    private final UUID targetUserId = UUID.randomUUID();
    private final UserPrincipal actor = new UserPrincipal(actorId, "admin@test.com", User.Role.ADMIN);

    @BeforeEach
    void setUp() {
        inviteTokenRepository = mock(InviteTokenRepository.class);
        userRepository = mock(UserRepository.class);
        userMapper = mock(UserMapper.class);
        InviteProperties inviteProperties = mock(InviteProperties.class);

        when(inviteProperties.getTtl()).thenReturn(Duration.ofHours(48));
        when(inviteTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service = new InviteService(inviteTokenRepository, userRepository, userMapper, inviteProperties);
    }

    private User buildUser(UUID id, boolean active) {
        return User.builder()
                .id(id)
                .email("target@test.com")
                .fullName("Target User")
                .role(User.Role.EXPERIMENTER)
                .active(active)
                .build();
    }

    private InviteToken pendingToken(User user) {
        return InviteToken.builder()
                .id(UUID.randomUUID())
                .user(user)
                .tokenHash("hash")
                .status(InviteToken.Status.PENDING)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
    }

    private InviteToken usedToken(User user) {
        return InviteToken.builder()
                .id(UUID.randomUUID())
                .user(user)
                .tokenHash("hash")
                .status(InviteToken.Status.USED)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
    }

    private InviteToken revokedToken(User user) {
        return InviteToken.builder()
                .id(UUID.randomUUID())
                .user(user)
                .tokenHash("hash")
                .status(InviteToken.Status.REVOKED)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
    }

    @Nested
    @DisplayName("getInviteByUserId")
    class GetInviteByUserId {

        @Test
        @DisplayName("инвайт найден → возвращает InviteInfoResponse")
        void found() {
            User user = buildUser(targetUserId, false);
            InviteToken token = pendingToken(user);
            InviteInfoResponse infoResponse = new InviteInfoResponse(
                    token.getId(), null, InviteToken.Status.PENDING, null, null, null, null,
                    token.getExpiresAt(), null);

            when(inviteTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(targetUserId))
                    .thenReturn(Optional.of(token));
            when(userMapper.toInviteInfoResponse(token)).thenReturn(infoResponse);

            InviteInfoResponse result = service.getInviteByUserId(targetUserId);

            assertThat(result).isEqualTo(infoResponse);
        }

        @Test
        @DisplayName("инвайт не найден → INVITE_TOKEN_NOT_FOUND")
        void notFound() {
            when(inviteTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(targetUserId))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getInviteByUserId(targetUserId))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVITE_TOKEN_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("generateAndSaveInviteToken")
    class GenerateAndSaveInviteToken {

        @Test
        @DisplayName("создаёт и сохраняет токен, возвращает raw token")
        void success() {
            User user = buildUser(targetUserId, false);
            User issuer = buildUser(actorId, true);

            String rawToken = service.generateAndSaveInviteToken(user, issuer);

            assertThat(rawToken).isNotBlank();
            verify(inviteTokenRepository).save(any(InviteToken.class));
        }
    }

    @Nested
    @DisplayName("resendInvite")
    class ResendInvite {

        @Test
        @DisplayName("пользователь активен → USER_ALREADY_ACTIVE")
        void userActive() {
            User activeUser = buildUser(targetUserId, true);
            InviteToken token = usedToken(activeUser);

            when(inviteTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(targetUserId))
                    .thenReturn(Optional.of(token));

            assertThatThrownBy(() -> service.resendInvite(targetUserId, actor))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.USER_ALREADY_ACTIVE);
        }

        @Test
        @DisplayName("инвайт не найден → INVITE_TOKEN_NOT_FOUND")
        void notFound() {
            when(inviteTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(targetUserId))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.resendInvite(targetUserId, actor))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVITE_TOKEN_NOT_FOUND);
        }

        @Test
        @DisplayName("токен PENDING → отзывает старый и создаёт новый")
        void pendingToken_revokeAndCreate() {
            User inactiveUser = buildUser(targetUserId, false);
            InviteToken existing = pendingToken(inactiveUser);
            User actorEntity = buildUser(actorId, true);
            InviteResponse inviteResponse = new InviteResponse(targetUserId, "new-token", "Save this token");

            when(inviteTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(targetUserId))
                    .thenReturn(Optional.of(existing));
            when(userRepository.findById(actorId)).thenReturn(Optional.of(actorEntity));
            when(userMapper.toInviteResponse(any(), any())).thenReturn(inviteResponse);

            InviteResponse result = service.resendInvite(targetUserId, actor);

            assertThat(result).isNotNull();
            assertThat(existing.getStatus()).isEqualTo(InviteToken.Status.REVOKED);
            assertThat(existing.getRevokedAt()).isNotNull();
            verify(inviteTokenRepository, times(2)).save(any(InviteToken.class));
        }

        @Test
        @DisplayName("токен USED (не PENDING) → не отзывает старый, создаёт новый")
        void usedToken_onlyCreate() {
            User inactiveUser = buildUser(targetUserId, false);
            InviteToken existing = usedToken(inactiveUser);
            User actorEntity = buildUser(actorId, true);
            InviteResponse inviteResponse = new InviteResponse(targetUserId, "new-token", "Save this token");

            when(inviteTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(targetUserId))
                    .thenReturn(Optional.of(existing));
            when(userRepository.findById(actorId)).thenReturn(Optional.of(actorEntity));
            when(userMapper.toInviteResponse(any(), any())).thenReturn(inviteResponse);

            service.resendInvite(targetUserId, actor);

            verify(inviteTokenRepository, times(1)).save(any(InviteToken.class));
            assertThat(existing.getStatus()).isEqualTo(InviteToken.Status.USED);
        }
    }

    @Nested
    @DisplayName("revokeInvite")
    class RevokeInvite {

        @Test
        @DisplayName("инвайт не найден → INVITE_TOKEN_NOT_FOUND")
        void notFound() {
            when(inviteTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(targetUserId))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.revokeInvite(targetUserId, actor))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVITE_TOKEN_NOT_FOUND);
        }

        @Test
        @DisplayName("инвайт уже отозван → INVITE_TOKEN_ALREADY_REVOKED")
        void alreadyRevoked() {
            User user = buildUser(targetUserId, false);
            InviteToken revoked = revokedToken(user);

            when(inviteTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(targetUserId))
                    .thenReturn(Optional.of(revoked));

            assertThatThrownBy(() -> service.revokeInvite(targetUserId, actor))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVITE_TOKEN_ALREADY_REVOKED);
        }

        @Test
        @DisplayName("успех → токен отозван")
        void success() {
            User user = buildUser(targetUserId, false);
            InviteToken token = pendingToken(user);
            User actorEntity = buildUser(actorId, true);

            when(inviteTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(targetUserId))
                    .thenReturn(Optional.of(token));
            when(userRepository.findById(actorId)).thenReturn(Optional.of(actorEntity));

            service.revokeInvite(targetUserId, actor);

            assertThat(token.getStatus()).isEqualTo(InviteToken.Status.REVOKED);
            assertThat(token.getRevokedAt()).isNotNull();
            assertThat(token.getRevokedBy()).isEqualTo(actorEntity);
            verify(inviteTokenRepository).save(token);
        }
    }

    @Nested
    @DisplayName("getAllInvites")
    class GetAllInvites {

        @Test
        @DisplayName("без фильтра статуса → передаёт null в репозиторий")
        void noFilter() {
            when(inviteTokenRepository.findByStatusFilter(isNull(), any(), any())).thenReturn(Page.empty());

            InviteListResponse result = service.getAllInvites(null, PageRequest.of(0, 10));

            assertThat(result).isNotNull();
            verify(inviteTokenRepository).findByStatusFilter(isNull(), any(Instant.class), any());
        }

        @Test
        @DisplayName("с фильтром статуса PENDING → передаёт 'PENDING' в репозиторий")
        void withStatusFilter() {
            when(inviteTokenRepository.findByStatusFilter(eq("PENDING"), any(), any()))
                    .thenReturn(Page.empty());

            InviteListResponse result = service.getAllInvites(InviteToken.Status.PENDING, PageRequest.of(0, 10));

            assertThat(result).isNotNull();
            verify(inviteTokenRepository).findByStatusFilter(eq("PENDING"), any(Instant.class), any());
        }
    }

    @Nested
    @DisplayName("getInviteHistoryByUserId")
    class GetInviteHistoryByUserId {

        @Test
        @DisplayName("история пуста → INVITE_TOKEN_NOT_FOUND")
        void empty() {
            when(inviteTokenRepository.findAllByUserIdOrderByCreatedAtDesc(targetUserId))
                    .thenReturn(Collections.emptyList());

            assertThatThrownBy(() -> service.getInviteHistoryByUserId(targetUserId))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVITE_TOKEN_NOT_FOUND);
        }

        @Test
        @DisplayName("история найдена → возвращает InviteHistoryResponse")
        void found() {
            User user = buildUser(targetUserId, false);
            InviteToken token = pendingToken(user);
            UserResponse userResponse = new UserResponse(targetUserId, "Target", "t@t.com",
                    User.Role.EXPERIMENTER, false, null);
            InviteHistoryResponse historyResponse = new InviteHistoryResponse(userResponse, 1, List.of());

            when(inviteTokenRepository.findAllByUserIdOrderByCreatedAtDesc(targetUserId))
                    .thenReturn(List.of(token));
            when(userMapper.toInviteHistoryResponse(user, List.of(token))).thenReturn(historyResponse);

            InviteHistoryResponse result = service.getInviteHistoryByUserId(targetUserId);

            assertThat(result).isEqualTo(historyResponse);
        }
    }
}
