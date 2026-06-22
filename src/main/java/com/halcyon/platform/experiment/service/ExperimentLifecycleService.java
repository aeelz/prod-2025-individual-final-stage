package com.halcyon.platform.experiment.service;

import com.halcyon.platform.common.infrastructure.web.exception.*;
import com.halcyon.platform.decide.cache.DecisionConfigCache;
import com.halcyon.platform.decide.domain.repository.SubjectParticipationRepository;
import com.halcyon.platform.experiment.domain.model.ApproverGroup;
import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.domain.model.ExperimentReview;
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
import com.halcyon.platform.notification.enums.NotificationEventType;
import com.halcyon.platform.notification.event.NotificationEventPublisher;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ExperimentLifecycleService {

    private final ExperimentService experimentService;
    private final ExperimentRepository experimentRepository;
    private final ExperimentReviewRepository reviewRepository;
    private final ApproverGroupRepository approverGroupRepository;
    private final SubjectParticipationRepository participationRepository;
    private final UserService userService;
    private final NotificationEventPublisher notificationEventPublisher;
    private final DecisionConfigCache decisionConfigCache;
    private final ExperimentLearningRepository learningRepository;

    @Value("${learning.enforce-on-complete:false}")
    private boolean enforceOnComplete;

    private static final int FALLBACK_MIN_APPROVALS = 1;

    @Transactional
    public ExperimentResponse submitForReview(UUID experimentId, UserPrincipal principal) {
        Experiment experiment = experimentService.findById(experimentId);

        assertTransition(experiment, ExperimentStatus.IN_REVIEW);
        isValidExperiment(experiment);

        experiment.setStatus(ExperimentStatus.IN_REVIEW);

        experiment = experimentService.save(experiment);
        log.info("Experiment submitted for review: id={}", experimentId);
        notificationEventPublisher.publishLifecycleEvent(experiment, NotificationEventType.EXPERIMENT_SUBMITTED_FOR_REVIEW);

        return experimentService.toResponse(experiment);
    }

    private void assertTransition(Experiment experiment, ExperimentStatus target) {
        if (!experiment.getStatus().canTransitionTo(target)) {
            throw new ConflictException(ErrorCode.TRANSITION_NOT_ALLOWED, target.toString());
        }
    }

    private void assertCurrentStatus(Experiment experiment, ExperimentStatus expected) {
        if (experiment.getStatus() != expected) {
            throw new ConflictException(
                    ErrorCode.TRANSITION_NOT_ALLOWED,
                    "Expected status '%s', but was '%s'".formatted(expected, experiment.getStatus()));
        }
    }

    private void isValidExperiment(Experiment experiment) {
        if (experiment.getVariants().isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_EXPERIMENT, "Cannot submit for review: no variants defined");
        }

        if (experiment.getMetrics().isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_EXPERIMENT, "Cannot submit for review: no metrics defined");
        }

        boolean hasPrimary = experiment.getMetrics().stream()
                .anyMatch(m -> Boolean.TRUE.equals(m.getIsPrimary()));

        if (!hasPrimary) {
            throw new BusinessException(ErrorCode.INVALID_EXPERIMENT,
                    "Cannot submit for review: at least one primary metric is required");
        }
    }

    @Transactional
    public ExperimentResponse review(UUID experimentId, UserPrincipal principal, ReviewRequest request) {
        Experiment experiment = experimentService.findById(experimentId);
        User reviewer = userService.findById(principal.id());

        validateExperimentInReview(experiment);
        validateReviewerPermission(experiment.getOwner().getId(), principal.id(), reviewer.getRole());

        if (reviewRepository.existsByExperimentIdAndReviewerIdAndExperimentVersion(experimentId, principal.id(),
                experiment.getVersion())) {
            throw new ConflictException(ErrorCode.REVIEWER_ALREADY_VOTED, principal.id().toString());
        }

        ExperimentReview.Decision decision = request.decisionAsEnum();

        if (decision != ExperimentReview.Decision.APPROVED
                && (request.comment() == null || request.comment().isBlank())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REVIEW_REQUEST,
                    "Comment is required for CHANGES_REQUESTED/REJECTED decisions");
        }

        var review = ExperimentReview.builder()
                .experiment(experiment)
                .reviewer(reviewer)
                .experimentVersion(experiment.getVersion())
                .decision(decision)
                .comment(request.comment())
                .build();
        reviewRepository.save(review);
        experiment.getReviews().add(review);

        setNewStatus(experiment, decision);
        experiment = experimentService.save(experiment);

        if (experiment.getStatus() == ExperimentStatus.APPROVED) {
            notificationEventPublisher.publishLifecycleEvent(experiment, NotificationEventType.EXPERIMENT_APPROVED);
        } else if (experiment.getStatus() == ExperimentStatus.REJECTED) {
            notificationEventPublisher.publishLifecycleEvent(experiment, NotificationEventType.EXPERIMENT_REJECTED);
        }

        return experimentService.toResponse(experiment);
    }

    private void validateExperimentInReview(Experiment experiment) {
        if (experiment.getStatus() != ExperimentStatus.IN_REVIEW) {
            throw new ConflictException(
                    ErrorCode.TRANSITION_NOT_ALLOWED,
                    "Cannot review experiment in status '%s'. Expected: IN_REVIEW"
                            .formatted(experiment.getStatus()));
        }
    }

    private void validateReviewerPermission(UUID experimentOwnerId, UUID reviewerId, User.Role reviewerRole) {
        if (experimentOwnerId.equals(reviewerId)) {
            throw new ForbiddenException(
                    ErrorCode.REVIEW_NOT_ALLOWED,
                    "Experiment owner cannot review their own experiment");
        }

        var approverGroup = approverGroupRepository.findByExperimenterId(experimentOwnerId);
        if (approverGroup.isPresent()) {
            if (!approverGroup.get().getApproverIds().contains(reviewerId)) {
                throw new ForbiddenException(
                        ErrorCode.REVIEW_NOT_ALLOWED,
                        "Reviewer is not in the approver group for this experimenter");
            }
        } else {
            if (reviewerRole != User.Role.ADMIN && reviewerRole != User.Role.APPROVER) {
                throw new ForbiddenException(
                        ErrorCode.REVIEW_NOT_ALLOWED,
                        "Only ADMIN or APPROVER can review when no approver group is configured");
            }
        }
    }

    private void setNewStatus(Experiment experiment, ExperimentReview.Decision decision) {
        switch (decision) {
            case APPROVED -> {
                long approvalCount = reviewRepository
                        .countByExperimentIdAndDecisionAndExperimentVersion(experiment.getId(), decision,
                                experiment.getVersion());
                int requiredApprovals = getRequiredApprovals(experiment.getOwner().getId());

                log.info(
                        "Review APPROVED for experiment {} (v{}): {}/{} approvals",
                        experiment.getId(),
                        experiment.getVersion(),
                        approvalCount,
                        requiredApprovals);

                if (approvalCount >= requiredApprovals) {
                    experiment.setStatus(ExperimentStatus.APPROVED);
                    log.info("Experiment approved (threshold reached): id={}", experiment.getId());
                }
            }
            case CHANGES_REQUESTED -> {
                experiment.setStatus(ExperimentStatus.DRAFT);
                experiment.setVersion(experiment.getVersion() + 1);
                log.info("Experiment returned to draft: id={}", experiment.getId());
            }
            case REJECTED -> {
                experiment.setStatus(ExperimentStatus.REJECTED);
                log.info("Experiment rejected: id={}", experiment.getId());
            }
        }
    }

    private int getRequiredApprovals(UUID experimentOwnerId) {
        return approverGroupRepository
                .findByExperimenterId(experimentOwnerId)
                .map(ApproverGroup::getMinApprovals)
                .orElse(FALLBACK_MIN_APPROVALS);
    }

    @Transactional
    public ExperimentResponse start(UUID experimentId) {
        Experiment experiment = experimentService.findById(experimentId);
        FeatureFlag flag = experiment.getFeatureFlag();
        assertCurrentStatus(experiment, ExperimentStatus.APPROVED);
        assertTransition(experiment, ExperimentStatus.RUNNING);

        boolean hasConflict = experimentRepository.existsByFlagKeyAndStatusIn(
                flag.getKey(),
                List.of(ExperimentStatus.RUNNING, ExperimentStatus.PAUSED, ExperimentStatus.ROLLBACK));

        if (hasConflict) {
            throw new ConflictException(
                    ErrorCode.INVALID_START_REQUEST,
                    "Cannot start: flag '%s' already has an active experiment".formatted(flag.getKey()));
        }

        experiment.setStatus(ExperimentStatus.RUNNING);
        experiment.setStartedAt(Instant.now());

        experiment = experimentService.save(experiment);
        decisionConfigCache.evictExperiment(flag.getKey());
        log.info("Experiment started: id={}, flagKey={}", experiment.getId(), flag.getKey());
        notificationEventPublisher.publishLifecycleEvent(experiment, NotificationEventType.EXPERIMENT_STARTED);

        return experimentService.toResponse(experiment);
    }

    @Transactional
    public ExperimentResponse pause(UUID experimentId) {
        Experiment experiment = experimentService.findById(experimentId);
        assertTransition(experiment, ExperimentStatus.PAUSED);

        experiment.setStatus(ExperimentStatus.PAUSED);
        experiment = experimentService.save(experiment);
        decisionConfigCache.evictExperiment(experiment.getFeatureFlag().getKey());
        log.info("Experiment paused: id={}", experiment.getId());
        notificationEventPublisher.publishLifecycleEvent(experiment, NotificationEventType.EXPERIMENT_PAUSED);

        return experimentService.toResponse(experiment);
    }

    @Transactional
    public ExperimentResponse rollbackToControl(UUID experimentId) {
        Experiment experiment = experimentService.findById(experimentId);
        assertTransition(experiment, ExperimentStatus.ROLLBACK);

        experiment.setStatus(ExperimentStatus.ROLLBACK);
        experiment = experimentService.save(experiment);
        decisionConfigCache.evictExperiment(experiment.getFeatureFlag().getKey());
        log.info("Experiment rolled back to control variant: id={}", experiment.getId());
        notificationEventPublisher.publishLifecycleEvent(experiment, NotificationEventType.EXPERIMENT_ROLLBACK);

        return experimentService.toResponse(experiment);
    }

    @Transactional
    public ExperimentResponse resume(UUID experimentId) {
        Experiment experiment = experimentService.findById(experimentId);
        assertCurrentStatus(experiment, ExperimentStatus.PAUSED);
        assertTransition(experiment, ExperimentStatus.RUNNING);

        experiment.setStatus(ExperimentStatus.RUNNING);
        experiment = experimentService.save(experiment);
        decisionConfigCache.evictExperiment(experiment.getFeatureFlag().getKey());
        log.info("Experiment resumed: id={}", experiment.getId());
        notificationEventPublisher.publishLifecycleEvent(experiment, NotificationEventType.EXPERIMENT_RESUMED);

        return experimentService.toResponse(experiment);
    }

    @Transactional
    public ExperimentResponse complete(UUID experimentId, CompleteExperimentRequest request) {
        Experiment experiment = experimentService.findById(experimentId);
        assertTransition(experiment, ExperimentStatus.COMPLETED);

        if (enforceOnComplete && !learningRepository.existsByExperimentIdAndIsCompleteTrue(experimentId)) {
            throw new ConflictException(ErrorCode.LEARNING_REQUIRED_FOR_COMPLETION, experimentId.toString());
        }

        if (request.outcomeAsEnum() == Experiment.Outcome.ROLLOUT_WINNER) {
            validateRolloutWinnerExperiment(experiment, request);
            experiment.setWinnerVariantId(request.winnerVariantId());
        }

        experiment.setStatus(ExperimentStatus.COMPLETED);
        experiment.setOutcome(request.outcomeAsEnum());
        experiment.setOutcomeComment(request.comment());
        experiment.setCompletedAt(Instant.now());

        experiment = experimentService.save(experiment);

        participationRepository.releaseByExperimentId(experimentId, Instant.now());
        decisionConfigCache.evictExperiment(experiment.getFeatureFlag().getKey());
        log.info(
                "Experiment completed: id={}, outcome={}",
                experimentId,
                request.outcomeAsEnum());
        notificationEventPublisher.publishLifecycleEvent(experiment, NotificationEventType.EXPERIMENT_COMPLETED);

        return experimentService.toResponse(experiment);
    }

    private void validateRolloutWinnerExperiment(Experiment experiment, CompleteExperimentRequest request) {
        if (request.winnerVariantId() == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_COMPLETE_REQUEST,
                    "Winner variant ID is required for ROLLOUT_WINNER outcome");
        }

        boolean variantExists = experiment.getVariants().stream()
                .anyMatch(v -> v.getId().equals(request.winnerVariantId()));
        if (!variantExists) {
            throw new NotFoundException(ErrorCode.VARIANT_NOT_FOUND, request.winnerVariantId().toString());
        }
    }

    @Transactional
    public ExperimentResponse archive(UUID experimentId) {
        Experiment experiment = experimentService.findById(experimentId);
        assertTransition(experiment, ExperimentStatus.ARCHIVED);

        experiment.setStatus(ExperimentStatus.ARCHIVED);
        experiment = experimentService.save(experiment);

        log.info("Experiment archived: id={}", experiment.getId());
        notificationEventPublisher.publishLifecycleEvent(experiment, NotificationEventType.EXPERIMENT_ARCHIVED);
        return experimentService.toResponse(experiment);
    }

    @Transactional
    public ExperimentResponse rework(UUID experimentId) {
        Experiment experiment = experimentService.findById(experimentId);
        assertTransition(experiment, ExperimentStatus.DRAFT);

        experiment.setStatus(ExperimentStatus.DRAFT);
        experiment.setVersion(experiment.getVersion() + 1);
        experiment = experimentService.save(experiment);

        log.info("Experiment returned to draft for rework: id={}", experiment.getId());
        notificationEventPublisher.publishLifecycleEvent(experiment, NotificationEventType.EXPERIMENT_REWORKED);
        return experimentService.toResponse(experiment);
    }
}
