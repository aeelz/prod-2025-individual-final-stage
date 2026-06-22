package com.halcyon.platform.iam.service;

import com.halcyon.platform.common.infrastructure.web.exception.*;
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
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final InviteTokenRepository inviteTokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthService authService;
    private final InviteService inviteService;
    private final PasswordEncoder passwordEncoder;
    private final AdminProperties adminProperties;
    private final UserMapper userMapper;

    @Transactional
    public void bootstrapAdmin() {
        if (userRepository.existsByRole(User.Role.ADMIN)) {
            log.info("Admin already exists, skipping bootstrap");
            return;
        }

        User admin = buildAdminFromProperties();

        userRepository.save(admin);
        log.info("Bootstrap: admin user '{}' created", admin.getFullName());
    }

    private User buildAdminFromProperties() {
        return User.builder()
                .fullName(adminProperties.getFullName())
                .email(adminProperties.getEmail())
                .passwordHash(passwordEncoder.encode(adminProperties.getPassword()))
                .role(User.Role.ADMIN)
                .active(true)
                .build();
    }

    @Transactional
    public InviteResponse createUser(CreateUserRequest request, UserPrincipal currentUser) {
        validateEmailIsUnique(request.email());

        User createdBy = findById(currentUser.id());
        User user = userMapper.toEntity(request);
        user.setCreatedBy(createdBy);
        userRepository.save(user);

        String rawToken = inviteService.generateAndSaveInviteToken(user, createdBy);
        log.info("Admin '{}' created user '{}' with role {}",
                createdBy.getFullName(), user.getFullName(), user.getRole());

        return userMapper.toInviteResponse(user, rawToken);
    }

    private void validateEmailIsUnique(String email) {
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException(ErrorCode.EMAIL_ALREADY_REGISTERED, email);
        }
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(UUID userId) {
        return userMapper.toUserResponse(findById(userId));
    }

    public User findById(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.USER_NOT_FOUND, userId.toString()));
    }

    @Transactional
    public TokenResponse acceptInvite(String rawToken, String password) {
        InviteToken invite = findAndValidateInviteToken(rawToken);

        User user = invite.getUser();
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setActive(true);

        user = userRepository.save(user);
        markInviteAsUsed(invite);

        log.info("User '{}' ({}) activated their account with role {}", user.getFullName(), user.getEmail(), user.getRole());
        return authService.loginDirectly(user);
    }

    private InviteToken findAndValidateInviteToken(String rawToken) {
        String tokenHash = HashUtil.sha256(rawToken);
        InviteToken invite = inviteTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new NotFoundException(ErrorCode.INVITE_TOKEN_NOT_FOUND));

        if (invite.isUsed()) {
            throw new BusinessException(ErrorCode.INVITE_TOKEN_ALREADY_USED);
        }
        if (invite.isExpired()) {
            throw new BusinessException(ErrorCode.INVITE_TOKEN_EXPIRED);
        }

        return invite;
    }

    private void markInviteAsUsed(InviteToken invite) {
        invite.setStatus(InviteToken.Status.USED);
        invite.setUsedAt(Instant.now());

        inviteTokenRepository.save(invite);
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UserPrincipal principal) {
        return getUserById(principal.id());
    }

    @Transactional
    public UserResponse updateUser(CreateUserRequest request, UUID userId, UserPrincipal actor) {
        User user = findById(userId);
        validateEmailUniquenessForUpdate(request.email(), user);

        user.setFullName(request.fullName());
        user.setEmail(request.email());
        user.setRole(request.roleAsEnum());
        userRepository.save(user);

        log.info("Admin '{}' updated user '{}': fullName='{}', email='{}', role={}",
                actor.email(), userId, request.fullName(), request.email(), request.roleAsEnum());

        return userMapper.toUserResponse(user);
    }

    private void validateEmailUniquenessForUpdate(String newEmail, User target) {
        if (newEmail.equals(target.getEmail())) {
            return;
        }

        if (userRepository.existsByEmail(newEmail)) {
            throw new ConflictException(ErrorCode.EMAIL_ALREADY_REGISTERED, newEmail);
        }
    }

    @Transactional
    public UserResponse activate(UUID userId, UserPrincipal actor) {
        validateNotSelf(userId, actor);

        User user = findById(userId);
        validateUserIsInactive(user);

        user.setActive(true);
        userRepository.save(user);

        log.info("Admin '{}' reactivated user '{}'", actor.email(), user.getEmail());
        return userMapper.toUserResponse(user);
    }

    private void validateNotSelf(UUID targetId, UserPrincipal actor) {
        if (targetId.equals(actor.id())) {
            throw new ForbiddenException(ErrorCode.CANNOT_MODIFY_SELF);
        }
    }

    private void validateUserIsInactive(User user) {
        if (user.isActive()) {
            throw new BusinessException(ErrorCode.USER_ALREADY_ACTIVE);
        }
    }

    @Transactional
    public void deactivate(UUID userId, UserPrincipal actor) {
        validateNotSelf(userId, actor);

        User user = findById(userId);
        validateUserIsActive(user);

        user.setActive(false);
        userRepository.save(user);

        int revoked = refreshTokenRepository.revokeAllByUserId(userId, Instant.now());
        log.info("Admin '{}' deactivated '{}', {} refresh tokens revoked",
                actor.email(), user.getEmail(), revoked);
    }

    private void validateUserIsActive(User user) {
        if (!user.isActive()) {
            throw new BusinessException(ErrorCode.USER_ALREADY_INACTIVE);
        }
    }

    @Transactional(readOnly = true)
    public UserListResponse getAllUsers(Pageable pageable) {
        Page<UserResponse> page = userRepository.findAll(pageable)
                .map(userMapper::toUserResponse);

        return UserListResponse.of(page);
    }
}
