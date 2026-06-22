package com.halcyon.platform.learning.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.common.infrastructure.web.exception.ConflictException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.domain.repository.ExperimentRepository;
import com.halcyon.platform.experiment.domain.repository.GuardrailTriggerRepository;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.UserService;
import com.halcyon.platform.learning.domain.model.ExperimentLearning;
import com.halcyon.platform.learning.domain.model.LearningChangeLog;
import com.halcyon.platform.learning.domain.repository.ExperimentLearningRepository;
import com.halcyon.platform.learning.domain.repository.LearningChangeLogRepository;
import com.halcyon.platform.learning.dto.request.CreateLearningRequest;
import com.halcyon.platform.learning.dto.request.UpdateLearningRequest;
import com.halcyon.platform.learning.dto.response.LearningChangeLogResponse;
import com.halcyon.platform.learning.dto.response.LearningResponse;
import com.halcyon.platform.learning.dto.response.SimilarLearningResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class LearningService {

    private final ExperimentLearningRepository learningRepository;
    private final LearningChangeLogRepository changeLogRepository;
    private final ExperimentRepository experimentRepository;
    private final GuardrailTriggerRepository guardrailTriggerRepository;
    private final UserService userService;
    private final ObjectMapper objectMapper;

    public LearningResponse create(UUID experimentId, CreateLearningRequest request, UserPrincipal principal) {
        if (learningRepository.existsByExperimentId(experimentId)) {
            throw new ConflictException(ErrorCode.LEARNING_ALREADY_EXISTS, experimentId.toString());
        }

        findExperiment(experimentId);
        User actor = userService.findById(principal.id());

        ExperimentLearning learning = ExperimentLearning.builder()
                .experimentId(experimentId)
                .hypothesis(request.getHypothesis())
                .mainMetricKey(request.getMainMetricKey())
                .guardrailsSummary(request.getGuardrailsSummary())
                .result(request.getResult() != null
                        ? request.resultAsEnum()
                        : null)
                .outcomeSummary(request.getOutcomeSummary())
                .tags(serializeList(request.getTags()))
                .links(serializeList(request.getLinks()))
                .notes(request.getNotes())
                .isComplete(request.isComplete())
                .createdBy(actor)
                .updatedBy(actor)
                .build();

        learning = learningRepository.save(learning);

        saveChangeLog(learning.getId(), actor, "CREATED", null, learning);
        log.info("Learning created: experimentId={}, id={}", experimentId, learning.getId());

        return toResponse(learning);
    }

    public LearningResponse update(UUID experimentId, UpdateLearningRequest request, UserPrincipal principal) {
        ExperimentLearning learning = findByExperimentId(experimentId);
        User actor = userService.findById(principal.id());

        ExperimentLearning beforeUpdate = buildSnapshotCopy(learning);

        applyUpdate(learning, request, actor);
        learning = learningRepository.save(learning);

        saveChangeLog(learning.getId(), actor, "UPDATED", beforeUpdate, learning);
        log.info("Learning updated: experimentId={}, id={}", experimentId, learning.getId());

        return toResponse(learning);
    }

    @Transactional(readOnly = true)
    public LearningResponse getByExperimentId(UUID experimentId) {
        return toResponse(findByExperimentId(experimentId));
    }

    @Transactional(readOnly = true)
    public List<LearningResponse> search(String query,
                                         String result,
                                         String mainMetricKey,
                                         UUID ownerId,
                                         Instant from,
                                         Instant to,
                                         String flagKey) {
        return learningRepository.search(query, result, mainMetricKey, ownerId, from, to, flagKey)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SimilarLearningResponse> findSimilar(UUID experimentId) {
        Experiment experiment = findExperiment(experimentId);
        String flagKey = experiment.getFeatureFlag().getKey();

        List<ExperimentLearning> byFlagKey = learningRepository.findSimilarByFlagKey(experimentId, flagKey);
        List<ExperimentLearning> byMetric = new ArrayList<>();
        List<ExperimentLearning> byTags = new ArrayList<>();
        List<ExperimentLearning> byVariantCount = new ArrayList<>();

        learningRepository.findByExperimentId(experimentId).ifPresent(learning -> {
            if (learning.getMainMetricKey() != null) {
                byMetric.addAll(learningRepository.findByMainMetricKey(experimentId, learning.getMainMetricKey()));
            }
            if (learning.getTags() != null) {
                byTags.addAll(learningRepository.findSimilarByTags(experimentId));
            }
        });

        List<ExperimentLearning> byGuardrail = new ArrayList<>(learningRepository.findSimilarByGuardrailMetric(experimentId));

        long variantCount = experiment.getVariants().size();
        if (variantCount > 0) {
            byVariantCount.addAll(learningRepository.findSimilarByVariantCount(experimentId, variantCount));
        }

        List<ExperimentLearning> combined = merge(byFlagKey, byMetric, byTags, byGuardrail, byVariantCount);

        return combined.stream()
                .map(l -> toSimilarResponse(l,
                        byFlagKey.contains(l),
                        byMetric.contains(l),
                        byTags.contains(l),
                        byGuardrail.contains(l),
                        byVariantCount.contains(l)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LearningChangeLogResponse> getChangeLog(UUID experimentId) {
        ExperimentLearning learning = findByExperimentId(experimentId);
        return changeLogRepository.findByLearningIdOrderByChangedAtDesc(learning.getId())
                .stream()
                .map(this::toChangeLogResponse)
                .toList();
    }

    private ExperimentLearning findByExperimentId(UUID experimentId) {
        return learningRepository.findByExperimentId(experimentId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.LEARNING_NOT_FOUND, experimentId.toString()));
    }

    private Experiment findExperiment(UUID experimentId) {
        return experimentRepository.findById(experimentId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.EXPERIMENT_NOT_FOUND, experimentId.toString()));
    }

    private void applyUpdate(ExperimentLearning learning, UpdateLearningRequest request, User actor) {
        if (request.getHypothesis() != null)
            learning.setHypothesis(request.getHypothesis());
        if (request.getMainMetricKey() != null)
            learning.setMainMetricKey(request.getMainMetricKey());
        if (request.getGuardrailsSummary() != null)
            learning.setGuardrailsSummary(request.getGuardrailsSummary());
        if (request.getResult() != null)
            learning.setResult(request.resultAsEnum());
        if (request.getOutcomeSummary() != null)
            learning.setOutcomeSummary(request.getOutcomeSummary());
        if (request.getTags() != null)
            learning.setTags(serializeList(request.getTags()));
        if (request.getLinks() != null)
            learning.setLinks(serializeList(request.getLinks()));
        if (request.getNotes() != null)
            learning.setNotes(request.getNotes());
        if (request.getIsComplete() != null)
            learning.setIsComplete(request.getIsComplete());
        learning.setUpdatedBy(actor);
    }

    private ExperimentLearning buildSnapshotCopy(ExperimentLearning source) {
        return ExperimentLearning.builder()
                .id(source.getId())
                .experimentId(source.getExperimentId())
                .hypothesis(source.getHypothesis())
                .mainMetricKey(source.getMainMetricKey())
                .guardrailsSummary(source.getGuardrailsSummary())
                .result(source.getResult())
                .outcomeSummary(source.getOutcomeSummary())
                .tags(source.getTags())
                .links(source.getLinks())
                .notes(source.getNotes())
                .isComplete(source.getIsComplete())
                .build();
    }

    private void saveChangeLog(UUID learningId,
                               User actor,
                               String action,
                               ExperimentLearning oldState,
                               ExperimentLearning newState) {
        LearningChangeLog entry = LearningChangeLog.builder()
                .learningId(learningId)
                .changedBy(actor)
                .action(action)
                .oldSnapshot(oldState != null
                        ? buildSnapshot(oldState)
                        : null)
                .newSnapshot(buildSnapshot(newState))
                .build();
        changeLogRepository.save(entry);
    }

    private String buildSnapshot(ExperimentLearning learning) {
        Map<String, Object> snapshot = new HashMap<>();
        snapshot.put("id", learning.getId());
        snapshot.put("experimentId", learning.getExperimentId());
        snapshot.put("hypothesis", learning.getHypothesis());
        snapshot.put("mainMetricKey", learning.getMainMetricKey());
        snapshot.put("result", learning.getResult() != null
                ? learning.getResult().name()
                : null);
        snapshot.put("outcomeSummary", learning.getOutcomeSummary());
        snapshot.put("notes", learning.getNotes());
        snapshot.put("isComplete", learning.getIsComplete());
        snapshot.put("tags", learning.getTags());
        snapshot.put("links", learning.getLinks());
        snapshot.put("guardrailsSummary", learning.getGuardrailsSummary());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }

    private String serializeList(Object value) {
        if (value == null)
            return null;
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private Object deserializeJson(String json) {
        if (json == null)
            return null;
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (JsonProcessingException e) {
            return json;
        }
    }

    @SafeVarargs
    private List<ExperimentLearning> merge(List<ExperimentLearning>... lists) {
        List<ExperimentLearning> result = new ArrayList<>();
        for (List<ExperimentLearning> list : lists) {
            for (ExperimentLearning item : list) {
                if (result.stream().noneMatch(r -> r.getId().equals(item.getId()))) {
                    result.add(item);
                }
            }
        }
        return result;
    }

    private boolean hadGuardrailTriggers(UUID experimentId) {
        return !guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(experimentId).isEmpty();
    }

    private LearningResponse toResponse(ExperimentLearning learning) {
        Experiment experiment = findExperiment(learning.getExperimentId());
        return LearningResponse.builder()
                .id(learning.getId())
                .experimentId(learning.getExperimentId())
                .flagKey(experiment.getFeatureFlag().getKey())
                .experimentName(experiment.getName())
                .hypothesis(learning.getHypothesis())
                .mainMetricKey(learning.getMainMetricKey())
                .guardrailsSummary(deserializeJson(learning.getGuardrailsSummary()))
                .result(learning.getResult() != null
                        ? learning.getResult().name()
                        : null)
                .outcomeSummary(learning.getOutcomeSummary())
                .tags(deserializeJson(learning.getTags()))
                .links(deserializeJson(learning.getLinks()))
                .notes(learning.getNotes())
                .isComplete(learning.getIsComplete())
                .createdById(learning.getCreatedBy().getId())
                .updatedById(learning.getUpdatedBy().getId())
                .createdAt(learning.getCreatedAt())
                .updatedAt(learning.getUpdatedAt())
                .build();
    }

    private SimilarLearningResponse toSimilarResponse(ExperimentLearning learning,
                                                      boolean byFlag,
                                                      boolean byMetric,
                                                      boolean byTags,
                                                      boolean byGuardrail,
                                                      boolean byVariantCount) {
        Experiment experiment = findExperiment(learning.getExperimentId());

        return SimilarLearningResponse.builder()
                .learningId(learning.getId())
                .experimentId(learning.getExperimentId())
                .experimentName(experiment.getName())
                .flagKey(experiment.getFeatureFlag().getKey())
                .result(learning.getResult() != null
                        ? learning.getResult().name()
                        : null)
                .outcomeSummary(learning.getOutcomeSummary())
                .mainMetricKey(learning.getMainMetricKey())
                .tags(deserializeJson(learning.getTags()))
                .links(deserializeJson(learning.getLinks()))
                .hadGuardrailTriggers(hadGuardrailTriggers(learning.getExperimentId()))
                .similarityReason(buildSimilarityReason(byFlag, byMetric, byTags, byGuardrail, byVariantCount))
                .completedAt(experiment.getCompletedAt())
                .build();
    }

    private String buildSimilarityReason(boolean byFlag,
                                         boolean byMetric,
                                         boolean byTags,
                                         boolean byGuardrail,
                                         boolean byVariantCount) {
        List<String> reasons = new ArrayList<>();
        if (byFlag)
            reasons.add("same flag key");
        if (byMetric)
            reasons.add("same metric");
        if (byTags)
            reasons.add("same functional zone");
        if (byGuardrail)
            reasons.add("same guardrail metric");
        if (byVariantCount)
            reasons.add("same variant structure");
        return String.join(" and ", reasons);
    }

    private LearningChangeLogResponse toChangeLogResponse(LearningChangeLog entry) {
        return LearningChangeLogResponse.builder()
                .id(entry.getId())
                .learningId(entry.getLearningId())
                .changedById(entry.getChangedBy().getId())
                .changedAt(entry.getChangedAt())
                .action(entry.getAction())
                .oldSnapshot(deserializeJson(entry.getOldSnapshot()))
                .newSnapshot(deserializeJson(entry.getNewSnapshot()))
                .build();
    }
}
