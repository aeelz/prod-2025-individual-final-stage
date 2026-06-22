package com.halcyon.platform.iam.service;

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
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final JwtProperties jwtProperties;
    private final UserMapper userMapper;

    @Transactional
    public TokenResponse login(String email, String password) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new AuthException(ErrorCode.INVALID_CREDENTIALS));

        validatePassword(password, user);
        validateUserIsActive(user);

        log.info("User '{}' logged in", email);
        return buildTokenResponse(user);
    }

    private void validatePassword(String rawPassword, User user) {
        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw new AuthException(ErrorCode.INVALID_CREDENTIALS);
        }
    }

    private void validateUserIsActive(User user) {
        if (!user.isActive()) {
            throw new AuthException(ErrorCode.ACCOUNT_NOT_ACTIVE);
        }
    }

    private IssuedToken issueRefreshToken(User user) {
        String rawToken = UUID.randomUUID().toString();

        var refreshToken = RefreshToken.builder()
                .user(user)
                .tokenHash(HashUtil.sha256(rawToken))
                .expiresAt(Instant.now().plus(jwtProperties.getRefreshTokenTtl()))
                .build();

        refreshTokenRepository.save(refreshToken);
        return new IssuedToken(rawToken);
    }

    private TokenResponse buildTokenResponse(User user) {
        String accessToken = jwtUtil.generateAccessToken(user);
        IssuedToken issued = issueRefreshToken(user);

        return userMapper.toTokenResponse(new TokenPair(accessToken, issued.rawToken()));
    }

    @Transactional
    public TokenResponse loginDirectly(User user) {
        log.info("User '{}' auto-logged in after invite acceptance", user.getEmail());
        return buildTokenResponse(user);
    }

    @Transactional
    public TokenResponse refresh(String rawRefreshToken) {
        RefreshToken refreshToken = findRefreshToken(rawRefreshToken);

        validateRefreshToken(refreshToken);
        validateUserIsActive(refreshToken.getUser());

        IssuedToken issued = rotateRefreshToken(refreshToken);
        String newAccessToken = jwtUtil.generateAccessToken(refreshToken.getUser());

        log.info("Tokens refreshed for user '{}'", refreshToken.getUser().getEmail());

        return userMapper.toTokenResponse(new TokenPair(newAccessToken, issued.rawToken()));
    }

    private RefreshToken findRefreshToken(String rawToken) {
        String tokenHash = HashUtil.sha256(rawToken);
        return refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new NotFoundException(ErrorCode.REFRESH_TOKEN_NOT_FOUND));
    }

    private void validateRefreshToken(RefreshToken token) {
        if (token.isRevoked()) {
            throw new AuthException(ErrorCode.TOKEN_REVOKED);
        }

        if (token.isExpired()) {
            throw new AuthException(ErrorCode.TOKEN_EXPIRED);
        }
    }

    private IssuedToken rotateRefreshToken(RefreshToken old) {
        revokeRefreshToken(old);
        return issueRefreshToken(old.getUser());
    }

    private void revokeRefreshToken(RefreshToken token) {
        token.setRevoked(true);
        token.setRevokedAt(Instant.now());

        refreshTokenRepository.save(token);
    }

    @Transactional
    public void logout(String rawRefreshToken, UserPrincipal actor) {
        RefreshToken refreshToken = findRefreshToken(rawRefreshToken);
        validateRefreshTokenOwnership(refreshToken, actor);
        validateRefreshToken(refreshToken);

        revokeRefreshToken(refreshToken);
        log.info("User '{}' logged out", actor.email());
    }

    private void validateRefreshTokenOwnership(RefreshToken token, UserPrincipal actor) {
        if (!token.getUser().getId().equals(actor.id())) {
            throw new ForbiddenException(ErrorCode.TOKEN_OWNER_MISMATCH);
        }
    }

    public record TokenPair(String accessToken, String refreshToken) {}

    private record IssuedToken(String rawToken) {}
}
