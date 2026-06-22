package com.halcyon.platform.experiment.service;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ConflictException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.experiment.domain.model.ApproverGroup;
import com.halcyon.platform.experiment.domain.repository.ApproverGroupRepository;
import com.halcyon.platform.experiment.dto.request.UpsertApproverGroupRequest;
import com.halcyon.platform.experiment.dto.response.ApproverGroupResponse;
import com.halcyon.platform.iam.service.UserService;
import java.util.HashSet;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ApproverGroupService {

    private final ApproverGroupRepository approverGroupRepository;
    private final UserService userService;

    @Transactional
    public ApproverGroupResponse upsert(UUID experimenterId, UpsertApproverGroupRequest request) {
        userService.findById(experimenterId);
        request.approverIds().forEach(userService::findById);

        validateMinApprovals(request);

        ApproverGroup group = buildApproverGroup(request, experimenterId);
        group = approverGroupRepository.save(group);

        log.info(
                "Upserted approver group for experimenter {}: minApprovals={}, members={}",
                experimenterId,
                group.getMinApprovals(),
                group.getApproverIds().size());

        return toResponse(group);
    }

    private void validateMinApprovals(UpsertApproverGroupRequest request) {
        if (request.minApprovals() > request.approverIds().size()) {
            throw new BusinessException(
                    ErrorCode.APPROVER_GROUP_MIN_APPROVALS_VIOLATION,
                    "minApprovals (%d) cannot exceed the number of members (%d)"
                            .formatted(request.minApprovals(), request.approverIds().size()));
        }
    }

    private ApproverGroup buildApproverGroup(UpsertApproverGroupRequest request, UUID experimenterId) {
        ApproverGroup group = approverGroupRepository
                .findByExperimenterId(experimenterId)
                .orElseGet(() -> ApproverGroup.builder()
                        .experimenterId(experimenterId)
                        .approverIds(new HashSet<>())
                        .build());

        group.setMinApprovals(request.minApprovals());
        group.getApproverIds().clear();
        group.getApproverIds().addAll(request.approverIds());

        return group;
    }

    @Transactional(readOnly = true)
    public ApproverGroupResponse getByExperimenterId(UUID experimenterId) {
        return toResponse(findByExperimenterId(experimenterId));
    }

    private ApproverGroup findByExperimenterId(UUID experimenterId) {
        return approverGroupRepository
                .findByExperimenterId(experimenterId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.APPROVER_GROUP_NOT_FOUND, experimenterId.toString()));
    }

    @Transactional
    public void delete(UUID experimenterId) {
        ApproverGroup group = findByExperimenterId(experimenterId);
        approverGroupRepository.delete(group);
        log.info("Deleted approver group for experimenter {}", experimenterId);
    }

    @Transactional
    public ApproverGroupResponse addMember(UUID experimenterId, UUID memberId) {
        ApproverGroup group = findByExperimenterId(experimenterId);
        userService.findById(memberId);

        if (group.getApproverIds().contains(memberId)) {
            throw new ConflictException(ErrorCode.APPROVER_ALREADY_IN_GROUP, memberId.toString());
        }

        group.getApproverIds().add(memberId);
        group = approverGroupRepository.save(group);

        log.info("Added member {} to approver group of experimenter {}", memberId, experimenterId);
        return toResponse(group);
    }

    @Transactional
    public ApproverGroupResponse removeMember(UUID experimenterId, UUID memberId) {
        ApproverGroup group = findByExperimenterId(experimenterId);

        if (!group.getApproverIds().contains(memberId)) {
            throw new NotFoundException(ErrorCode.APPROVER_NOT_IN_GROUP, memberId.toString());
        }

        validateRemoveMemberRequest(group);

        group.getApproverIds().remove(memberId);
        group = approverGroupRepository.save(group);

        log.info("Removed member {} from approver group of experimenter {}", memberId, experimenterId);
        return toResponse(group);
    }

    private void validateRemoveMemberRequest(ApproverGroup group) {
        int membersAfterRemoval = group.getApproverIds().size() - 1;
        if (group.getMinApprovals() > membersAfterRemoval) {
            throw new BusinessException(
                    ErrorCode.APPROVER_GROUP_MIN_APPROVALS_VIOLATION,
                    "Cannot remove member: minApprovals (%d) would exceed remaining member count (%d)"
                            .formatted(group.getMinApprovals(), membersAfterRemoval));
        }
    }

    private ApproverGroupResponse toResponse(ApproverGroup group) {
        return new ApproverGroupResponse(
                group.getId(),
                group.getExperimenterId(),
                group.getMinApprovals(),
                group.getApproverIds(),
                group.getCreatedAt());
    }
}
