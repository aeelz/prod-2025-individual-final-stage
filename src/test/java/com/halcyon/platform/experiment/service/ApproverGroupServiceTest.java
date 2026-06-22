package com.halcyon.platform.experiment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ConflictException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.experiment.domain.model.ApproverGroup;
import com.halcyon.platform.experiment.domain.repository.ApproverGroupRepository;
import com.halcyon.platform.experiment.dto.request.UpsertApproverGroupRequest;
import com.halcyon.platform.experiment.dto.response.ApproverGroupResponse;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.service.UserService;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("ApproverGroupService")
class ApproverGroupServiceTest {

    private ApproverGroupRepository approverGroupRepository;
    private UserService userService;
    private ApproverGroupService service;

    private final UUID experimenterId = UUID.randomUUID();
    private final UUID approverId1 = UUID.randomUUID();
    private final UUID approverId2 = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        approverGroupRepository = mock(ApproverGroupRepository.class);
        userService = mock(UserService.class);
        service = new ApproverGroupService(approverGroupRepository, userService);
    }

    private ApproverGroup group(Set<UUID> approvers, int minApprovals) {
        return ApproverGroup.builder()
                .id(UUID.randomUUID())
                .experimenterId(experimenterId)
                .approverIds(new HashSet<>(approvers))
                .minApprovals(minApprovals)
                .build();
    }

    private UpsertApproverGroupRequest upsertRequest(int minApprovals, UUID... approvers) {
        return new UpsertApproverGroupRequest(minApprovals, new HashSet<>(Set.of(approvers)));
    }

    private User stubUser() {
        return User.builder().id(UUID.randomUUID()).build();
    }

    @Nested
    @DisplayName("upsert")
    class Upsert {

        @Test
        @DisplayName("minApprovals > кол-во участников → APPROVER_GROUP_MIN_APPROVALS_VIOLATION")
        void minApprovalsExceedsMembers_throws() {
            when(userService.findById(any())).thenReturn(stubUser());
            UpsertApproverGroupRequest request = upsertRequest(3, approverId1, approverId2);

            assertThatThrownBy(() -> service.upsert(experimenterId, request))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.APPROVER_GROUP_MIN_APPROVALS_VIOLATION);
        }

        @Test
        @DisplayName("experimenter не существует → NotFoundException")
        void experimenterNotFound_throws() {
            doThrow(new NotFoundException(ErrorCode.USER_NOT_FOUND, experimenterId.toString()))
                    .when(userService).findById(experimenterId);

            assertThatThrownBy(() -> service.upsert(experimenterId, upsertRequest(1, approverId1)))
                    .isInstanceOf(NotFoundException.class);
        }

        @Test
        @DisplayName("один из approvers не существует → NotFoundException")
        void approverNotFound_throws() {
            when(userService.findById(experimenterId)).thenReturn(stubUser());
            doThrow(new NotFoundException(ErrorCode.USER_NOT_FOUND, approverId1.toString()))
                    .when(userService).findById(approverId1);

            assertThatThrownBy(() -> service.upsert(experimenterId, upsertRequest(1, approverId1)))
                    .isInstanceOf(NotFoundException.class);
        }

        @Test
        @DisplayName("группы нет — создаётся новая")
        void newGroupCreated() {
            when(userService.findById(any())).thenReturn(stubUser());
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.empty());

            ApproverGroup saved = group(Set.of(approverId1), 1);
            when(approverGroupRepository.save(any())).thenReturn(saved);

            ApproverGroupResponse response = service.upsert(experimenterId, upsertRequest(1, approverId1));

            assertThat(response.experimenterId()).isEqualTo(experimenterId);
            verify(approverGroupRepository).save(any());
        }

        @Test
        @DisplayName("группа существует — полностью заменяется")
        void existingGroupReplaced() {
            when(userService.findById(any())).thenReturn(stubUser());
            ApproverGroup existing = group(Set.of(approverId1), 1);
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.of(existing));

            ApproverGroup updated = group(Set.of(approverId1, approverId2), 2);
            when(approverGroupRepository.save(any())).thenReturn(updated);

            ApproverGroupResponse response = service.upsert(experimenterId, upsertRequest(2, approverId1, approverId2));

            assertThat(response.minApprovals()).isEqualTo(2);
            assertThat(response.approverIds()).containsExactlyInAnyOrder(approverId1, approverId2);
        }
    }

    @Nested
    @DisplayName("getByExperimenterId")
    class GetByExperimenterId {

        @Test
        @DisplayName("группа не найдена → APPROVER_GROUP_NOT_FOUND")
        void notFound_throws() {
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getByExperimenterId(experimenterId))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.APPROVER_GROUP_NOT_FOUND);
        }

        @Test
        @DisplayName("группа найдена — возвращается response")
        void found_returnsResponse() {
            ApproverGroup g = group(Set.of(approverId1), 1);
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.of(g));

            ApproverGroupResponse response = service.getByExperimenterId(experimenterId);

            assertThat(response.experimenterId()).isEqualTo(experimenterId);
            assertThat(response.approverIds()).containsExactly(approverId1);
        }
    }

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        @DisplayName("группа не найдена → NotFoundException")
        void notFound_throws() {
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.delete(experimenterId))
                    .isInstanceOf(NotFoundException.class);
        }

        @Test
        @DisplayName("группа найдена — удаляется")
        void found_deleted() {
            ApproverGroup g = group(Set.of(approverId1), 1);
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.of(g));

            service.delete(experimenterId);

            verify(approverGroupRepository).delete(g);
        }
    }

    @Nested
    @DisplayName("addMember")
    class AddMember {

        @Test
        @DisplayName("группа не найдена → NotFoundException")
        void groupNotFound_throws() {
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.addMember(experimenterId, approverId1))
                    .isInstanceOf(NotFoundException.class);
        }

        @Test
        @DisplayName("участник уже в группе → APPROVER_ALREADY_IN_GROUP")
        void alreadyInGroup_throws() {
            ApproverGroup g = group(Set.of(approverId1), 1);
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.of(g));
            when(userService.findById(approverId1)).thenReturn(stubUser());

            assertThatThrownBy(() -> service.addMember(experimenterId, approverId1))
                    .isInstanceOf(ConflictException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.APPROVER_ALREADY_IN_GROUP);
        }

        @Test
        @DisplayName("новый участник добавляется")
        void success() {
            ApproverGroup g = group(Set.of(approverId1), 1);
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.of(g));
            when(userService.findById(approverId2)).thenReturn(stubUser());
            when(approverGroupRepository.save(any())).thenReturn(g);

            service.addMember(experimenterId, approverId2);

            assertThat(g.getApproverIds()).contains(approverId2);
        }
    }

    @Nested
    @DisplayName("removeMember")
    class RemoveMember {

        @Test
        @DisplayName("группа не найдена → NotFoundException")
        void groupNotFound_throws() {
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.removeMember(experimenterId, approverId1))
                    .isInstanceOf(NotFoundException.class);
        }

        @Test
        @DisplayName("участника нет в группе → APPROVER_NOT_IN_GROUP")
        void notInGroup_throws() {
            ApproverGroup g = group(Set.of(approverId1), 1);
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.of(g));

            assertThatThrownBy(() -> service.removeMember(experimenterId, approverId2))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.APPROVER_NOT_IN_GROUP);
        }

        @Test
        @DisplayName("удаление нарушит minApprovals → APPROVER_GROUP_MIN_APPROVALS_VIOLATION")
        void violatesMinApprovals_throws() {
            ApproverGroup g = group(Set.of(approverId1), 1);
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.of(g));

            assertThatThrownBy(() -> service.removeMember(experimenterId, approverId1))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.APPROVER_GROUP_MIN_APPROVALS_VIOLATION);
        }

        @Test
        @DisplayName("удаление не нарушает minApprovals → успех")
        void success() {
            ApproverGroup g = group(Set.of(approverId1, approverId2), 1);
            when(approverGroupRepository.findByExperimenterId(experimenterId)).thenReturn(Optional.of(g));
            when(approverGroupRepository.save(any())).thenReturn(g);

            service.removeMember(experimenterId, approverId1);

            assertThat(g.getApproverIds()).doesNotContain(approverId1);
        }
    }
}
