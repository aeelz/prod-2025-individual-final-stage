package com.halcyon.platform.experiment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ConflictException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.ForbiddenException;
import com.halcyon.platform.decide.domain.repository.SubjectParticipationRepository;
import com.halcyon.platform.experiment.domain.model.*;
import com.halcyon.platform.experiment.domain.repository.ApproverGroupRepository;
import com.halcyon.platform.experiment.domain.repository.ExperimentRepository;
import com.halcyon.platform.experiment.domain.repository.ExperimentReviewRepository;
import com.halcyon.platform.experiment.dto.request.CompleteExperimentRequest;
import com.halcyon.platform.experiment.dto.request.ReviewRequest;
import com.halcyon.platform.experiment.dto.response.ExperimentResponse;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.UserService;
import com.halcyon.platform.learning.domain.repository.ExperimentLearningRepository;
import com.halcyon.platform.notification.event.NotificationEventPublisher;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("ExperimentLifecycleService")
class ExperimentLifecycleServiceTest {

    private ExperimentService experimentService;
    private ExperimentRepository experimentRepository;
    private ExperimentReviewRepository reviewRepository;
    private ApproverGroupRepository approverGroupRepository;
    private SubjectParticipationRepository participationRepository;
    private UserService userService;
    private ExperimentLearningRepository learningRepository;
    private ExperimentLifecycleService service;

    @BeforeEach
    void setUp() {
        experimentService = mock(ExperimentService.class);
        experimentRepository = mock(ExperimentRepository.class);
        reviewRepository = mock(ExperimentReviewRepository.class);
        approverGroupRepository = mock(ApproverGroupRepository.class);
        participationRepository = mock(SubjectParticipationRepository.class);
        userService = mock(UserService.class);
        learningRepository = mock(ExperimentLearningRepository.class);
        NotificationEventPublisher notificationEventPublisher = mock(NotificationEventPublisher.class);
        var decisionConfigCache = mock(com.halcyon.platform.decide.cache.DecisionConfigCache.class);

        service = new ExperimentLifecycleService(
                experimentService, experimentRepository, reviewRepository,
                approverGroupRepository, participationRepository, userService, notificationEventPublisher,
                decisionConfigCache, learningRepository);
    }

    private final UUID experimentId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();
    private final UUID reviewerId = UUID.randomUUID();

    private User owner() {
        return User.builder().id(ownerId).build();
    }

    private User reviewer() {
        return User.builder().id(reviewerId).role(User.Role.APPROVER).build();
    }

    private UserPrincipal ownerPrincipal() {
        return new UserPrincipal(ownerId, "owner@test.com", User.Role.EXPERIMENTER);
    }

    private UserPrincipal reviewerPrincipal() {
        return new UserPrincipal(reviewerId, "reviewer@test.com", User.Role.APPROVER);
    }

    private FeatureFlag flag() {
        return FeatureFlag.builder()
                .key("btn_color")
                .valueType(FeatureFlag.ValueType.BOOLEAN)
                .defaultValue("false")
                .build();
    }

    private Experiment experiment(ExperimentStatus status) {
        return Experiment.builder()
                .id(experimentId)
                .status(status)
                .featureFlag(flag())
                .owner(owner())
                .name("Test")
                .trafficPercentage(new BigDecimal("0.5"))
                .salt("testsalt")
                .build();
    }

    private Experiment experimentWithVariantsAndMetrics(ExperimentStatus status) {
        Experiment exp = experiment(status);

        Variant control = Variant.builder().id(UUID.randomUUID()).key("control").isControl(true)
                .value("false").weight(new BigDecimal("0.25")).build();
        Variant treatment = Variant.builder().id(UUID.randomUUID()).key("treatment").isControl(false)
                .value("true").weight(new BigDecimal("0.25")).build();
        exp.addVariant(control);
        exp.addVariant(treatment);

        ExperimentMetric primaryMetric = ExperimentMetric.builder()
                .key("clicks").isPrimary(true).build();
        exp.addMetric(primaryMetric);

        return exp;
    }

    private ExperimentResponse stubResponse(Experiment exp) {
        return ExperimentResponse.builder().id(exp.getId()).status(exp.getStatus().name()).build();
    }

    @Nested
    @DisplayName("submitForReview")
    class SubmitForReview {

        @Test
        @DisplayName("неверный статус → TRANSITION_NOT_ALLOWED")
        void wrongStatus_throws() {
            Experiment exp = experiment(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.submitForReview(experimentId, ownerPrincipal()))
                    .isInstanceOf(ConflictException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.TRANSITION_NOT_ALLOWED);
        }

        @Test
        @DisplayName("нет вариантов → INVALID_EXPERIMENT")
        void noVariants_throws() {
            Experiment exp = experiment(ExperimentStatus.DRAFT);
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.submitForReview(experimentId, ownerPrincipal()))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.INVALID_EXPERIMENT);
        }

        @Test
        @DisplayName("нет метрик → INVALID_EXPERIMENT")
        void noMetrics_throws() {
            Experiment exp = experiment(ExperimentStatus.DRAFT);
            exp.addVariant(Variant.builder().id(UUID.randomUUID()).key("c").isControl(true)
                    .value("v").weight(BigDecimal.ONE).build());
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.submitForReview(experimentId, ownerPrincipal()))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.INVALID_EXPERIMENT);
        }

        @Test
        @DisplayName("нет primary метрики → INVALID_EXPERIMENT")
        void noPrimaryMetric_throws() {
            Experiment exp = experiment(ExperimentStatus.DRAFT);
            exp.addVariant(Variant.builder().id(UUID.randomUUID()).key("c").isControl(true)
                    .value("v").weight(BigDecimal.ONE).build());
            exp.addMetric(ExperimentMetric.builder().key("clicks").isPrimary(false).build());
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.submitForReview(experimentId, ownerPrincipal()))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.INVALID_EXPERIMENT);
        }

        @Test
        @DisplayName("успех → статус IN_REVIEW")
        void success_setsInReview() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.DRAFT);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.submitForReview(experimentId, ownerPrincipal());

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.IN_REVIEW);
            verify(reviewRepository, never()).deleteAllByExperimentId(any());
        }
    }

    @Nested
    @DisplayName("review")
    class Review {

        @Test
        @DisplayName("эксперимент не в IN_REVIEW → TRANSITION_NOT_ALLOWED")
        void notInReview_throws() {
            Experiment exp = experiment(ExperimentStatus.DRAFT);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(userService.findById(reviewerId)).thenReturn(reviewer());

            assertThatThrownBy(() -> service.review(experimentId, reviewerPrincipal(),
                    new ReviewRequest("APPROVED", null)))
                            .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("владелец пытается проревьюить свой эксперимент → REVIEW_NOT_ALLOWED")
        void ownerCannotReviewOwnExperiment_throws() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.IN_REVIEW);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(userService.findById(ownerId)).thenReturn(owner());

            assertThatThrownBy(() -> service.review(experimentId, ownerPrincipal(),
                    new ReviewRequest("APPROVED", null)))
                            .isInstanceOf(ForbiddenException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.REVIEW_NOT_ALLOWED);
        }

        @Test
        @DisplayName("ревьюер не в approver group → REVIEW_NOT_ALLOWED")
        void reviewerNotInGroup_throws() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.IN_REVIEW);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(userService.findById(reviewerId)).thenReturn(reviewer());

            UUID otherApprover = UUID.randomUUID();
            ApproverGroup group = ApproverGroup.builder()
                    .experimenterId(ownerId)
                    .approverIds(new HashSet<>(Set.of(otherApprover)))
                    .minApprovals(1).build();
            when(approverGroupRepository.findByExperimenterId(ownerId)).thenReturn(Optional.of(group));

            assertThatThrownBy(() -> service.review(experimentId, reviewerPrincipal(),
                    new ReviewRequest("APPROVED", null)))
                            .isInstanceOf(ForbiddenException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.REVIEW_NOT_ALLOWED);
        }

        @Test
        @DisplayName("ревьюер уже голосовал → REVIEWER_ALREADY_VOTED")
        void alreadyVoted_throws() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.IN_REVIEW);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(userService.findById(reviewerId)).thenReturn(reviewer());
            when(approverGroupRepository.findByExperimenterId(ownerId)).thenReturn(Optional.empty());
            when(reviewRepository.existsByExperimentIdAndReviewerIdAndExperimentVersion(experimentId, reviewerId,
                    exp.getVersion())).thenReturn(true);

            assertThatThrownBy(() -> service.review(experimentId, reviewerPrincipal(),
                    new ReviewRequest("APPROVED", null)))
                            .isInstanceOf(ConflictException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.REVIEWER_ALREADY_VOTED);
        }

        @Test
        @DisplayName("CHANGES_REQUESTED без комментария → INVALID_REVIEW_REQUEST")
        void changesRequestedWithoutComment_throws() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.IN_REVIEW);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(userService.findById(reviewerId)).thenReturn(reviewer());
            when(approverGroupRepository.findByExperimenterId(ownerId)).thenReturn(Optional.empty());
            when(reviewRepository.existsByExperimentIdAndReviewerIdAndExperimentVersion(any(), any(), anyInt()))
                    .thenReturn(false);

            assertThatThrownBy(() -> service.review(experimentId, reviewerPrincipal(),
                    new ReviewRequest("CHANGES_REQUESTED", null)))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.INVALID_REVIEW_REQUEST);
        }

        @Test
        @DisplayName("REJECTED без комментария → INVALID_REVIEW_REQUEST")
        void rejectedWithoutComment_throws() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.IN_REVIEW);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(userService.findById(reviewerId)).thenReturn(reviewer());
            when(approverGroupRepository.findByExperimenterId(ownerId)).thenReturn(Optional.empty());
            when(reviewRepository.existsByExperimentIdAndReviewerIdAndExperimentVersion(any(), any(), anyInt()))
                    .thenReturn(false);

            assertThatThrownBy(() -> service.review(experimentId, reviewerPrincipal(),
                    new ReviewRequest("REJECTED", "  ")))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.INVALID_REVIEW_REQUEST);
        }

        @Test
        @DisplayName("APPROVED, порог не достигнут → остаётся IN_REVIEW")
        void approved_thresholdNotReached_staysInReview() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.IN_REVIEW);
            setupApprovedReview(exp, 0L, 2);

            service.review(experimentId, reviewerPrincipal(), new ReviewRequest("APPROVED", null));

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.IN_REVIEW);
        }

        @Test
        @DisplayName("APPROVED, порог достигнут → статус APPROVED")
        void approved_thresholdReached_statusApproved() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.IN_REVIEW);
            setupApprovedReview(exp, 1L, 1);

            service.review(experimentId, reviewerPrincipal(), new ReviewRequest("APPROVED", null));

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.APPROVED);
        }

        @Test
        @DisplayName("CHANGES_REQUESTED → статус DRAFT")
        void changesRequested_setsDraft() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.IN_REVIEW);
            setupReview(exp);

            service.review(experimentId, reviewerPrincipal(), new ReviewRequest("CHANGES_REQUESTED", "needs work"));

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.DRAFT);
        }

        @Test
        @DisplayName("REJECTED → статус REJECTED")
        void rejected_setsRejected() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.IN_REVIEW);
            setupReview(exp);

            service.review(experimentId, reviewerPrincipal(), new ReviewRequest("REJECTED", "too risky"));

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.REJECTED);
        }

        @Test
        @DisplayName("нет approver group — fallback minApprovals=1, один APPROVED достаточен")
        void noApproverGroup_fallbackMinOne() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.IN_REVIEW);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(userService.findById(reviewerId)).thenReturn(reviewer());
            when(approverGroupRepository.findByExperimenterId(ownerId)).thenReturn(Optional.empty());
            when(reviewRepository.existsByExperimentIdAndReviewerIdAndExperimentVersion(any(), any(), anyInt()))
                    .thenReturn(false);
            when(reviewRepository.save(any())).thenAnswer(i -> i.getArgument(0));
            when(reviewRepository.countByExperimentIdAndDecisionAndExperimentVersion(eq(experimentId),
                    eq(ExperimentReview.Decision.APPROVED), anyInt()))
                            .thenReturn(1L);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.review(experimentId, reviewerPrincipal(), new ReviewRequest("APPROVED", null));

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.APPROVED);
        }

        private void setupReview(Experiment exp) {
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(userService.findById(reviewerId)).thenReturn(reviewer());
            when(approverGroupRepository.findByExperimenterId(ownerId)).thenReturn(Optional.empty());
            when(reviewRepository.existsByExperimentIdAndReviewerIdAndExperimentVersion(any(), any(), anyInt()))
                    .thenReturn(false);
            when(reviewRepository.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));
        }

        private void setupApprovedReview(Experiment exp, long approvalCount, int minApprovals) {
            setupReview(exp);
            ApproverGroup group = ApproverGroup.builder()
                    .experimenterId(ownerId)
                    .approverIds(new HashSet<>(Set.of(reviewerId)))
                    .minApprovals(minApprovals).build();
            when(approverGroupRepository.findByExperimenterId(ownerId)).thenReturn(Optional.of(group));
            when(reviewRepository.countByExperimentIdAndDecisionAndExperimentVersion(eq(experimentId),
                    eq(ExperimentReview.Decision.APPROVED), anyInt()))
                            .thenReturn(approvalCount);
        }
    }

    @Nested
    @DisplayName("start")
    class Start {

        @Test
        @DisplayName("неверный статус → TRANSITION_NOT_ALLOWED")
        void wrongStatus_throws() {
            Experiment exp = experiment(ExperimentStatus.DRAFT);
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.start(experimentId))
                    .isInstanceOf(ConflictException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.TRANSITION_NOT_ALLOWED);
        }

        @Test
        @DisplayName("конфликт (уже есть активный тест) при старте → INVALID_START_REQUEST")
        void conflict_throws() {
            Experiment exp = experiment(ExperimentStatus.APPROVED);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentRepository.existsByFlagKeyAndStatusIn(any(), any())).thenReturn(true);

            assertThatThrownBy(() -> service.start(experimentId))
                    .isInstanceOf(ConflictException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.INVALID_START_REQUEST);
        }

        @Test
        @DisplayName("нет конфликтов → RUNNING, startedAt проставлен")
        void success_setsRunning() {
            Experiment exp = experiment(ExperimentStatus.APPROVED);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentRepository.existsByFlagKeyAndStatusIn(any(), any())).thenReturn(false);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.start(experimentId);

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.RUNNING);
            assertThat(exp.getStartedAt()).isNotNull();
        }
    }

    @Nested
    @DisplayName("pause")
    class Pause {

        @Test
        @DisplayName("не из RUNNING → TRANSITION_NOT_ALLOWED")
        void wrongStatus_throws() {
            Experiment exp = experiment(ExperimentStatus.DRAFT);
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.pause(experimentId))
                    .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("из RUNNING → PAUSED")
        void success_setsPaused() {
            Experiment exp = experiment(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.pause(experimentId);

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.PAUSED);
        }
    }

    @Nested
    @DisplayName("rollbackToControl")
    class RollbackToControl {

        @Test
        @DisplayName("не из RUNNING → TRANSITION_NOT_ALLOWED")
        void wrongStatus_throws() {
            Experiment exp = experiment(ExperimentStatus.PAUSED);
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.rollbackToControl(experimentId))
                    .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("из RUNNING → ROLLBACK")
        void success_setsRollback() {
            Experiment exp = experiment(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.rollbackToControl(experimentId);

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.ROLLBACK);
        }
    }

    @Nested
    @DisplayName("resume")
    class Resume {

        @Test
        @DisplayName("не из PAUSED → TRANSITION_NOT_ALLOWED")
        void wrongStatus_throws() {
            Experiment exp = experiment(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.resume(experimentId))
                    .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("из PAUSED → RUNNING")
        void success_setsRunning() {
            Experiment exp = experiment(ExperimentStatus.PAUSED);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.resume(experimentId);

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.RUNNING);
        }
    }

    @Nested
    @DisplayName("complete")
    class Complete {

        @Test
        @DisplayName("неверный статус → TRANSITION_NOT_ALLOWED")
        void wrongStatus_throws() {
            Experiment exp = experiment(ExperimentStatus.DRAFT);
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.complete(experimentId,
                    new CompleteExperimentRequest("NO_EFFECT", "ok", null)))
                            .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("ROLLOUT_WINNER без winnerVariantId → INVALID_COMPLETE_REQUEST")
        void rolloutWinnerNoVariantId_throws() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.complete(experimentId,
                    new CompleteExperimentRequest("ROLLOUT_WINNER", "good", null)))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.INVALID_COMPLETE_REQUEST);
        }

        @Test
        @DisplayName("ROLLOUT_WINNER с несуществующим variantId → VARIANT_NOT_FOUND")
        void rolloutWinnerVariantNotFound_throws() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.complete(experimentId,
                    new CompleteExperimentRequest("ROLLOUT_WINNER", "good", UUID.randomUUID())))
                            .isInstanceOf(com.halcyon.platform.common.infrastructure.web.exception.NotFoundException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.VARIANT_NOT_FOUND);
        }

        @Test
        @DisplayName("ROLLOUT_WINNER успех → COMPLETED, winnerVariantId и outcome сохранены, участия освобождены")
        void rolloutWinner_success() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.RUNNING);
            UUID winnerId = exp.getVariants().getFirst().getId();
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.complete(experimentId, new CompleteExperimentRequest("ROLLOUT_WINNER", "winner!", winnerId));

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.COMPLETED);
            assertThat(exp.getOutcome()).isEqualTo(Experiment.Outcome.ROLLOUT_WINNER);
            assertThat(exp.getWinnerVariantId()).isEqualTo(winnerId);
            assertThat(exp.getCompletedAt()).isNotNull();
            verify(participationRepository).releaseByExperimentId(eq(experimentId), any(Instant.class));
        }

        @Test
        @DisplayName("NO_EFFECT успех → COMPLETED, outcome сохранён, участия освобождены")
        void noEffect_success() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.complete(experimentId, new CompleteExperimentRequest("NO_EFFECT", "meh", null));

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.COMPLETED);
            assertThat(exp.getOutcome()).isEqualTo(Experiment.Outcome.NO_EFFECT);
            verify(participationRepository).releaseByExperimentId(eq(experimentId), any(Instant.class));
        }

        @Test
        @DisplayName("ROLLBACK outcome (из ROLLBACK статуса) → COMPLETED")
        void rollbackOutcome_fromRollbackStatus_success() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.ROLLBACK);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.complete(experimentId, new CompleteExperimentRequest("ROLLBACK", "rolled back", null));

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.COMPLETED);
            assertThat(exp.getOutcome()).isEqualTo(Experiment.Outcome.ROLLBACK);
            verify(participationRepository).releaseByExperimentId(eq(experimentId), any(Instant.class));
        }

        @Test
        @DisplayName("PAUSED → COMPLETED с NO_EFFECT (валидный переход)")
        void pausedToCompleted_success() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.PAUSED);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.complete(experimentId, new CompleteExperimentRequest("NO_EFFECT", "no diff", null));

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.COMPLETED);
            assertThat(exp.getOutcome()).isEqualTo(Experiment.Outcome.NO_EFFECT);
            assertThat(exp.getCompletedAt()).isNotNull();
            verify(participationRepository).releaseByExperimentId(eq(experimentId), any(Instant.class));
        }

        @Test
        @DisplayName("PAUSED → COMPLETED с ROLLOUT_WINNER → выбранный вариант сохранён")
        void pausedToCompleted_rolloutWinner_success() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.PAUSED);
            UUID winnerId = exp.getVariants().getFirst().getId();
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.complete(experimentId, new CompleteExperimentRequest("ROLLOUT_WINNER", "winner", winnerId));

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.COMPLETED);
            assertThat(exp.getOutcome()).isEqualTo(Experiment.Outcome.ROLLOUT_WINNER);
            assertThat(exp.getWinnerVariantId()).isEqualTo(winnerId);
        }

        @Test
        @DisplayName("outcomeComment сохраняется при завершении")
        void complete_outcomeCommentSaved() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.complete(experimentId,
                    new CompleteExperimentRequest("NO_EFFECT", "hypothesis was wrong", null));

            assertThat(exp.getOutcomeComment()).isEqualTo("hypothesis was wrong");
        }

        @Test
        @DisplayName("completedAt проставляется при завершении")
        void complete_completedAtSet() {
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.complete(experimentId,
                    new CompleteExperimentRequest("NO_EFFECT", "flat", null));

            assertThat(exp.getCompletedAt()).isNotNull();
        }

        @Test
        @DisplayName("enforce-on-complete включён, learning отсутствует → LEARNING_REQUIRED_FOR_COMPLETION")
        void enforceOnComplete_noLearning_throws() {
            org.springframework.test.util.ReflectionTestUtils.setField(service, "enforceOnComplete", true);
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(learningRepository.existsByExperimentIdAndIsCompleteTrue(experimentId)).thenReturn(false);

            assertThatThrownBy(() -> service.complete(experimentId,
                    new CompleteExperimentRequest("NO_EFFECT", "ok", null)))
                            .isInstanceOf(ConflictException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.LEARNING_REQUIRED_FOR_COMPLETION);
        }

        @Test
        @DisplayName("enforce-on-complete включён, learning существует но isComplete=false → LEARNING_REQUIRED_FOR_COMPLETION")
        void enforceOnComplete_learningIncomplete_throws() {
            org.springframework.test.util.ReflectionTestUtils.setField(service, "enforceOnComplete", true);
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(learningRepository.existsByExperimentIdAndIsCompleteTrue(experimentId)).thenReturn(false);

            assertThatThrownBy(() -> service.complete(experimentId,
                    new CompleteExperimentRequest("NO_EFFECT", "ok", null)))
                            .isInstanceOf(ConflictException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.LEARNING_REQUIRED_FOR_COMPLETION);
        }

        @Test
        @DisplayName("enforce-on-complete включён, learning существует и isComplete=true → завершение успешно")
        void enforceOnComplete_withCompleteLearning_succeeds() {
            org.springframework.test.util.ReflectionTestUtils.setField(service, "enforceOnComplete", true);
            Experiment exp = experimentWithVariantsAndMetrics(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(learningRepository.existsByExperimentIdAndIsCompleteTrue(experimentId)).thenReturn(true);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.complete(experimentId, new CompleteExperimentRequest("NO_EFFECT", "done", null));

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.COMPLETED);
        }
    }

    @Nested
    @DisplayName("archive")
    class Archive {

        @Test
        @DisplayName("не из COMPLETED → TRANSITION_NOT_ALLOWED")
        void wrongStatus_throws() {
            Experiment exp = experiment(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.archive(experimentId))
                    .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("из COMPLETED → ARCHIVED")
        void success_setsArchived() {
            Experiment exp = experiment(ExperimentStatus.COMPLETED);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.archive(experimentId);

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.ARCHIVED);
        }
    }

    @Nested
    @DisplayName("rework")
    class Rework {

        @Test
        @DisplayName("не из REJECTED → TRANSITION_NOT_ALLOWED")
        void wrongStatus_throws() {
            Experiment exp = experiment(ExperimentStatus.RUNNING);
            when(experimentService.findById(experimentId)).thenReturn(exp);

            assertThatThrownBy(() -> service.rework(experimentId))
                    .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("из REJECTED → DRAFT")
        void success_setsDraft() {
            Experiment exp = experiment(ExperimentStatus.REJECTED);
            when(experimentService.findById(experimentId)).thenReturn(exp);
            when(experimentService.save(any())).thenAnswer(i -> i.getArgument(0));
            when(experimentService.toResponse(any())).thenReturn(stubResponse(exp));

            service.rework(experimentId);

            assertThat(exp.getStatus()).isEqualTo(ExperimentStatus.DRAFT);
            verify(reviewRepository, never()).deleteAllByExperimentId(any());
        }
    }
}
