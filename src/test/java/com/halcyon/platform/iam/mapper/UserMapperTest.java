package com.halcyon.platform.iam.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.iam.domain.model.InviteToken;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.dto.request.CreateUserRequest;
import com.halcyon.platform.iam.dto.response.InviteHistoryResponse;
import com.halcyon.platform.iam.dto.response.InviteInfoResponse;
import com.halcyon.platform.iam.dto.response.InviteResponse;
import com.halcyon.platform.iam.dto.response.TokenResponse;
import com.halcyon.platform.iam.dto.response.UserResponse;
import com.halcyon.platform.iam.service.AuthService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("UserMapper")
class UserMapperTest {

    private UserMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new UserMapperImpl();
    }

    private User buildUser(UUID id) {
        return User.builder()
                .id(id)
                .fullName("Ivan Petrov")
                .email("ivan@test.com")
                .role(User.Role.EXPERIMENTER)
                .active(true)
                .build();
    }

    private InviteToken buildInviteToken(InviteToken.Status status, Instant expiresAt, User user) {
        return InviteToken.builder()
                .id(UUID.randomUUID())
                .user(user)
                .tokenHash("some-hash")
                .status(status)
                .expiresAt(expiresAt)
                .build();
    }

    @Nested
    @DisplayName("toEntity")
    class ToEntity {

        @Test
        @DisplayName("maps fullName, email, role; active=false; ignores id/passwordHash/createdBy")
        void mapsCorrectly() {
            var request = new CreateUserRequest("John Doe", "john@test.com", "APPROVER");

            User entity = mapper.toEntity(request);

            assertThat(entity.getFullName()).isEqualTo("John Doe");
            assertThat(entity.getEmail()).isEqualTo("john@test.com");
            assertThat(entity.getRole()).isEqualTo(User.Role.APPROVER);
            assertThat(entity.isActive()).isFalse();
            assertThat(entity.getId()).isNull();
            assertThat(entity.getPasswordHash()).isNull();
        }
    }

    @Nested
    @DisplayName("toInviteResponse")
    class ToInviteResponse {

        @Test
        @DisplayName("maps userId and inviteToken; note has constant value")
        void mapsCorrectly() {
            UUID userId = UUID.randomUUID();
            User user = buildUser(userId);

            InviteResponse response = mapper.toInviteResponse(user, "raw-token-xyz");

            assertThat(response.userId()).isEqualTo(userId);
            assertThat(response.inviteToken()).isEqualTo("raw-token-xyz");
            assertThat(response.note()).isEqualTo("Save this token — it will not be shown again");
        }
    }

    @Nested
    @DisplayName("toUserResponse")
    class ToUserResponse {

        @Test
        @DisplayName("maps all User fields to UserResponse")
        void mapsCorrectly() {
            UUID id = UUID.randomUUID();
            Instant createdAt = Instant.now();
            User user = User.builder()
                    .id(id)
                    .fullName("Maria")
                    .email("maria@test.com")
                    .role(User.Role.ADMIN)
                    .active(true)
                    .createdAt(createdAt)
                    .build();

            UserResponse response = mapper.toUserResponse(user);

            assertThat(response.id()).isEqualTo(id);
            assertThat(response.fullName()).isEqualTo("Maria");
            assertThat(response.email()).isEqualTo("maria@test.com");
            assertThat(response.role()).isEqualTo(User.Role.ADMIN);
            assertThat(response.active()).isTrue();
            assertThat(response.createdAt()).isEqualTo(createdAt);
        }
    }

    @Nested
    @DisplayName("toTokenResponse")
    class ToTokenResponse {

        @Test
        @DisplayName("maps accessToken and refreshToken from TokenPair")
        void mapsCorrectly() {
            var pair = new AuthService.TokenPair("access-123", "refresh-456");

            TokenResponse response = mapper.toTokenResponse(pair);

            assertThat(response.accessToken()).isEqualTo("access-123");
            assertThat(response.refreshToken()).isEqualTo("refresh-456");
        }
    }

    @Nested
    @DisplayName("resolveStatus")
    class ResolveStatus {

        @Test
        @DisplayName("USED status → returns USED")
        void used() {
            User user = buildUser(UUID.randomUUID());
            InviteToken token = buildInviteToken(InviteToken.Status.USED, Instant.now().plusSeconds(100), user);

            assertThat(mapper.resolveStatus(token)).isEqualTo(InviteToken.Status.USED);
        }

        @Test
        @DisplayName("REVOKED status → returns REVOKED")
        void revoked() {
            User user = buildUser(UUID.randomUUID());
            InviteToken token = buildInviteToken(InviteToken.Status.REVOKED, Instant.now().plusSeconds(100), user);

            assertThat(mapper.resolveStatus(token)).isEqualTo(InviteToken.Status.REVOKED);
        }

        @Test
        @DisplayName("PENDING with past expiresAt → returns EXPIRED")
        void expired() {
            User user = buildUser(UUID.randomUUID());
            InviteToken token = buildInviteToken(InviteToken.Status.PENDING, Instant.now().minusSeconds(60), user);

            assertThat(mapper.resolveStatus(token)).isEqualTo(InviteToken.Status.EXPIRED);
        }

        @Test
        @DisplayName("PENDING with future expiresAt → returns PENDING")
        void pending() {
            User user = buildUser(UUID.randomUUID());
            InviteToken token = buildInviteToken(InviteToken.Status.PENDING, Instant.now().plusSeconds(3600), user);

            assertThat(mapper.resolveStatus(token)).isEqualTo(InviteToken.Status.PENDING);
        }
    }

    @Nested
    @DisplayName("toInviteInfoResponse")
    class ToInviteInfoResponse {

        @Test
        @DisplayName("maps invite token fields including nested user")
        void mapsCorrectly() {
            UUID userId = UUID.randomUUID();
            User user = buildUser(userId);
            UUID issuedById = UUID.randomUUID();
            User issuer = buildUser(issuedById);
            InviteToken token = InviteToken.builder()
                    .id(UUID.randomUUID())
                    .user(user)
                    .tokenHash("h")
                    .status(InviteToken.Status.PENDING)
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .issuedBy(issuer)
                    .build();

            InviteInfoResponse response = mapper.toInviteInfoResponse(token);

            assertThat(response.user().id()).isEqualTo(userId);
            assertThat(response.issuedBy()).isEqualTo(issuedById);
            assertThat(response.revokedBy()).isNull();
            assertThat(response.status()).isEqualTo(InviteToken.Status.PENDING);
        }

        @Test
        @DisplayName("REVOKED token with revokedBy → maps revokedBy UUID")
        void revokedToken() {
            User user = buildUser(UUID.randomUUID());
            UUID revokedById = UUID.randomUUID();
            User revoker = buildUser(revokedById);
            InviteToken token = InviteToken.builder()
                    .id(UUID.randomUUID())
                    .user(user)
                    .tokenHash("h")
                    .status(InviteToken.Status.REVOKED)
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .revokedBy(revoker)
                    .revokedAt(Instant.now())
                    .build();

            InviteInfoResponse response = mapper.toInviteInfoResponse(token);

            assertThat(response.revokedBy()).isEqualTo(revokedById);
            assertThat(response.status()).isEqualTo(InviteToken.Status.REVOKED);
        }
    }

    @Nested
    @DisplayName("toInviteHistoryResponse")
    class ToInviteHistoryResponse {

        @Test
        @DisplayName("maps user and creates entries list with correct totalCount")
        void mapsCorrectly() {
            UUID userId = UUID.randomUUID();
            User user = buildUser(userId);
            InviteToken t1 = buildInviteToken(InviteToken.Status.USED, Instant.now().plusSeconds(3600), user);
            InviteToken t2 = buildInviteToken(InviteToken.Status.PENDING, Instant.now().plusSeconds(3600), user);

            InviteHistoryResponse response = mapper.toInviteHistoryResponse(user, List.of(t1, t2));

            assertThat(response.user().id()).isEqualTo(userId);
            assertThat(response.totalCount()).isEqualTo(2);
            assertThat(response.entries()).hasSize(2);
        }

        @Test
        @DisplayName("empty invites list → totalCount=0")
        void emptyList() {
            User user = buildUser(UUID.randomUUID());

            InviteHistoryResponse response = mapper.toInviteHistoryResponse(user, List.of());

            assertThat(response.totalCount()).isZero();
            assertThat(response.entries()).isEmpty();
        }
    }
}
