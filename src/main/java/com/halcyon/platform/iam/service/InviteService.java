package com.halcyon.platform.iam.service;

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
import com.halcyon.platform.iam.mapper.UserMapper;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.util.HashUtil;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class InviteService {

    private final InviteTokenRepository inviteTokenRepository;
    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final InviteProperties inviteProperties;

    @Transactional(readOnly = true)
    public InviteInfoResponse getInviteByUserId(UUID userId) {
        return userMapper.toInviteInfoResponse(findInviteByUserId(userId));
    }

    private InviteToken findInviteByUserId(UUID userId) {
        return inviteTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(userId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.INVITE_TOKEN_NOT_FOUND));
    }

    @Transactional
    public InviteResponse resendInvite(UUID userId, UserPrincipal actor) {
        InviteToken existing = findInviteByUserId(userId);
        validateUserNotActive(existing.getUser());

        User actorEntity = resolveActor(actor);

        if (existing.isPending()) {
            revokeToken(existing, actorEntity);
        }

        String rawToken = generateAndSaveInviteToken(existing.getUser(), actorEntity);
        log.info("Admin '{}' reissued invite for user '{}'", actor.email(), existing.getUser().getEmail());

        return userMapper.toInviteResponse(existing.getUser(), rawToken);
    }

    private void validateUserNotActive(User user) {
        if (user.isActive()) {
            throw new BusinessException(ErrorCode.USER_ALREADY_ACTIVE);
        }
    }

    private User resolveActor(UserPrincipal principal) {
        return userRepository.findById(principal.id())
                .orElseThrow(() -> new NotFoundException(ErrorCode.USER_NOT_FOUND, principal.id().toString()));
    }

    private void revokeToken(InviteToken invite, User actor) {
        invite.setStatus(InviteToken.Status.REVOKED);
        invite.setRevokedBy(actor);
        invite.setRevokedAt(Instant.now());
        inviteTokenRepository.save(invite);
    }

    public String generateAndSaveInviteToken(User user, User issuedBy) {
        String rawToken = UUID.randomUUID().toString();

        var invite = InviteToken.builder()
                .user(user)
                .tokenHash(HashUtil.sha256(rawToken))
                .expiresAt(Instant.now().plus(inviteProperties.getTtl()))
                .status(InviteToken.Status.PENDING)
                .issuedBy(issuedBy)
                .build();

        inviteTokenRepository.save(invite);
        return rawToken;
    }

    @Transactional
    public void revokeInvite(UUID userId, UserPrincipal actor) {
        InviteToken invite = findInviteByUserId(userId);
        validateInviteNotAlreadyRevoked(invite);

        revokeToken(invite, resolveActor(actor));
        log.info("Admin '{}' revoked invite for user '{}'", actor.email(), userId);
    }

    private void validateInviteNotAlreadyRevoked(InviteToken invite) {
        if (invite.isRevoked()) {
            throw new BusinessException(ErrorCode.INVITE_TOKEN_ALREADY_REVOKED);
        }
    }

    @Transactional(readOnly = true)
    public InviteListResponse getAllInvites(InviteToken.Status status, Pageable pageable) {
        Page<InviteInfoResponse> page = fetchPageByStatus(status, pageable)
                .map(userMapper::toInviteInfoResponse);
        return InviteListResponse.of(page);
    }

    private Page<InviteToken> fetchPageByStatus(InviteToken.Status status, Pageable pageable) {
        String statusValue = status != null
                ? status.name()
                : null;
        return inviteTokenRepository.findByStatusFilter(statusValue, Instant.now(), pageable);
    }

    @Transactional(readOnly = true)
    public InviteHistoryResponse getInviteHistoryByUserId(UUID userId) {
        List<InviteToken> invites = inviteTokenRepository.findAllByUserIdOrderByCreatedAtDesc(userId);

        if (invites.isEmpty()) {
            throw new NotFoundException(ErrorCode.INVITE_TOKEN_NOT_FOUND, userId.toString());
        }

        User user = invites.getFirst().getUser();
        return userMapper.toInviteHistoryResponse(user, invites);
    }
}
