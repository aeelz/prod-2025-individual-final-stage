package com.halcyon.platform.iam.mapper;

import com.halcyon.platform.iam.domain.model.InviteToken;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.dto.request.CreateUserRequest;
import com.halcyon.platform.iam.dto.response.*;
import com.halcyon.platform.iam.service.AuthService;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.Named;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface UserMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "passwordHash", ignore = true)
    @Mapping(target = "active", constant = "false")
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "role", expression = "java(request.roleAsEnum())")
    User toEntity(CreateUserRequest request);

    @Mapping(target = "userId", source = "user.id")
    @Mapping(target = "inviteToken", source = "rawInviteToken")
    @Mapping(target = "note", constant = "Save this token — it will not be shown again")
    InviteResponse toInviteResponse(User user, String rawInviteToken);

    @Mapping(target = "user", source = "invite.user")
    @Mapping(target = "status", source = "invite", qualifiedByName = "resolveStatus")
    @Mapping(target = "issuedBy", source = "invite.issuedBy.id")
    @Mapping(target = "revokedBy", source = "invite.revokedBy.id")
    InviteInfoResponse toInviteInfoResponse(InviteToken invite);

    UserResponse toUserResponse(User user);

    TokenResponse toTokenResponse(AuthService.TokenPair pair);

    @Mapping(target = "status", source = "invite", qualifiedByName = "resolveStatus")
    @Mapping(target = "issuedBy", source = "invite.issuedBy.id")
    @Mapping(target = "revokedBy", source = "invite.revokedBy.id")
    InviteHistoryResponse.Entry toHistoryEntry(InviteToken invite);

    default InviteHistoryResponse toInviteHistoryResponse(User user, List<InviteToken> invites) {
        List<InviteHistoryResponse.Entry> entries = invites.stream()
                .map(this::toHistoryEntry)
                .toList();

        return new InviteHistoryResponse(toUserResponse(user), entries.size(), entries);
    }

    @Named("resolveStatus")
    default InviteToken.Status resolveStatus(InviteToken invite) {
        if (invite.isUsed())
            return InviteToken.Status.USED;
        if (invite.isRevoked())
            return InviteToken.Status.REVOKED;
        if (invite.isExpired())
            return InviteToken.Status.EXPIRED;

        return InviteToken.Status.PENDING;
    }
}
