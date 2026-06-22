package com.halcyon.platform.iam.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.halcyon.platform.iam.config.JwtProperties;
import com.halcyon.platform.iam.domain.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("JwtUtil")
class JwtUtilTest {

    private static final String SECRET = "test-secret-key-that-is-long-enough-for-hmac256-sign";

    private JwtUtil jwtUtil;
    private User user;

    @BeforeEach
    void setUp() {
        JwtProperties props = new JwtProperties();
        props.setSecret(SECRET);
        props.setAccessTokenTtl(Duration.ofMinutes(15));
        props.setRefreshTokenTtl(Duration.ofDays(7));
        jwtUtil = new JwtUtil(props);

        user = User.builder()
                .id(UUID.randomUUID())
                .fullName("Ivan Ivanov")
                .email("ivan@test.com")
                .role(User.Role.EXPERIMENTER)
                .active(true)
                .build();
    }

    @Nested
    @DisplayName("generateAccessToken")
    class GenerateAccessToken {

        @Test
        @DisplayName("returns non-blank JWT string")
        void returnsToken() {
            String token = jwtUtil.generateAccessToken(user);
            assertThat(token).isNotBlank();
        }

        @Test
        @DisplayName("token subject equals userId")
        void subjectIsUserId() {
            String token = jwtUtil.generateAccessToken(user);
            Claims claims = jwtUtil.parseAndValidate(token);
            assertThat(claims.getSubject()).isEqualTo(user.getId().toString());
        }

        @Test
        @DisplayName("token contains role claim")
        void hasRoleClaim() {
            String token = jwtUtil.generateAccessToken(user);
            Claims claims = jwtUtil.parseAndValidate(token);
            assertThat(claims.get("role", String.class)).isEqualTo("EXPERIMENTER");
        }

        @Test
        @DisplayName("token contains fullName claim")
        void hasFullNameClaim() {
            String token = jwtUtil.generateAccessToken(user);
            Claims claims = jwtUtil.parseAndValidate(token);
            assertThat(claims.get("fullName", String.class)).isEqualTo("Ivan Ivanov");
        }

        @Test
        @DisplayName("token has non-null issued-at and expiration")
        void hasIssuedAtAndExpiry() {
            String token = jwtUtil.generateAccessToken(user);
            Claims claims = jwtUtil.parseAndValidate(token);
            assertThat(claims.getIssuedAt()).isNotNull();
            assertThat(claims.getExpiration()).isNotNull();
        }
    }

    @Nested
    @DisplayName("isValid")
    class IsValid {

        @Test
        @DisplayName("valid token → true")
        void validToken() {
            String token = jwtUtil.generateAccessToken(user);
            assertThat(jwtUtil.isValid(token)).isTrue();
        }

        @Test
        @DisplayName("garbage string → false")
        void garbage() {
            assertThat(jwtUtil.isValid("not.a.jwt")).isFalse();
        }

        @Test
        @DisplayName("malformed single-segment token → false")
        void malformedToken() {
            assertThat(jwtUtil.isValid("onlyone")).isFalse();
        }

        @Test
        @DisplayName("token signed with different key → false")
        void wrongKey() {
            JwtProperties otherProps = new JwtProperties();
            otherProps.setSecret("completely-different-secret-key-for-other-util-tests");
            otherProps.setAccessTokenTtl(Duration.ofMinutes(15));
            JwtUtil otherUtil = new JwtUtil(otherProps);

            String token = otherUtil.generateAccessToken(user);
            assertThat(jwtUtil.isValid(token)).isFalse();
        }

        @Test
        @DisplayName("expired token → false")
        void expiredToken() {
            JwtProperties expiredProps = new JwtProperties();
            expiredProps.setSecret(SECRET);
            expiredProps.setAccessTokenTtl(Duration.ofMillis(-1000));
            JwtUtil expiredUtil = new JwtUtil(expiredProps);

            String token = expiredUtil.generateAccessToken(user);
            assertThat(jwtUtil.isValid(token)).isFalse();
        }
    }

    @Nested
    @DisplayName("parseAndValidate")
    class ParseAndValidate {

        @Test
        @DisplayName("invalid token → throws JwtException")
        void invalid_throws() {
            assertThatThrownBy(() -> jwtUtil.parseAndValidate("bad.token.here"))
                    .isInstanceOf(JwtException.class);
        }

        @Test
        @DisplayName("valid token → returns claims without exception")
        void valid_returnsClaims() {
            String token = jwtUtil.generateAccessToken(user);
            Claims claims = jwtUtil.parseAndValidate(token);
            assertThat(claims).isNotNull();
        }
    }
}
