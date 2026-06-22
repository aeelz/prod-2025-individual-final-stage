package com.halcyon.platform.decide.service;

import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.decide.cache.DecisionConfigCache;
import com.halcyon.platform.decide.cache.ExperimentDecisionInfo;
import com.halcyon.platform.decide.cache.FlagDecisionInfo;
import com.halcyon.platform.decide.cache.PolicyInfo;
import com.halcyon.platform.decide.cache.VariantDecisionInfo;
import com.halcyon.platform.decide.domain.model.Decision;
import com.halcyon.platform.decide.domain.model.SubjectParticipation;
import com.halcyon.platform.decide.domain.repository.DecisionRepository;
import com.halcyon.platform.decide.domain.repository.SubjectParticipationRepository;
import com.halcyon.platform.decide.dto.request.DecideRequest;
import com.halcyon.platform.decide.dto.response.DecideResponse;
import com.halcyon.platform.decide.util.MurmurHash3;
import com.halcyon.platform.dsl.service.TargetingEngine;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.flag.service.ValueTypeValidator;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Instant;
import java.util.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class DecisionService {

    private final DecisionConfigCache decisionConfigCache;
    private final DecisionRepository decisionRepository;
    private final ValueTypeValidator valueTypeValidator;
    private final SubjectParticipationRepository participationRepository;
    private final TargetingEngine targetingEngine;

    private final Timer decideTimer;
    private final Counter decideExperimentCounter;
    private final Counter decideDefaultCounter;

    public DecisionService(
                           DecisionConfigCache decisionConfigCache,
                           DecisionRepository decisionRepository,
                           ValueTypeValidator valueTypeValidator,
                           SubjectParticipationRepository participationRepository,
                           TargetingEngine targetingEngine,
                           MeterRegistry meterRegistry) {
        this.decisionConfigCache = decisionConfigCache;
        this.decisionRepository = decisionRepository;
        this.valueTypeValidator = valueTypeValidator;
        this.participationRepository = participationRepository;
        this.targetingEngine = targetingEngine;

        this.decideTimer = Timer.builder("halcyon.decide.duration")
                .description("Time to process a decide request")
                .register(meterRegistry);
        this.decideExperimentCounter = Counter.builder("halcyon.decide.result")
                .tag("reason", "experiment")
                .description("Decisions returning experiment variant")
                .register(meterRegistry);
        this.decideDefaultCounter = Counter.builder("halcyon.decide.result")
                .tag("reason", "default")
                .description("Decisions returning default value")
                .register(meterRegistry);
    }

    @Transactional
    public DecideResponse decide(DecideRequest request) {
        return decideTimer.record(() -> {
            Map<String, Object> attributes = request.attributes() != null
                    ? request.attributes()
                    : Collections.emptyMap();

            PolicyInfo policy = decisionConfigCache.loadPolicy();
            String subjectId = request.subjectId();

            ConflictResolutionResult resolution = determineAllowedExperiments(subjectId, request.flagKeys(), policy);

            Map<String, DecideResponse.FlagDecision> decisions = new LinkedHashMap<>();
            for (String flagKey : request.flagKeys()) {
                FlagDecisionInfo flag = decisionConfigCache.findFlag(flagKey);
                DecideResponse.FlagDecision decision = decideForFlag(flagKey, subjectId, attributes, flag,
                        policy, resolution);
                decisions.put(flagKey, decision);
            }

            return DecideResponse.builder().decisions(decisions).build();
        });
    }

    private record ConflictResolutionResult(Set<UUID> allowedIds, Map<UUID, UUID> lostToMap) {}

    private ConflictResolutionResult determineAllowedExperiments(String subjectId,
                                                                 List<String> flagKeys,
                                                                 PolicyInfo policy) {
        List<ExperimentDecisionInfo> candidates = collectRunningCandidates(flagKeys);
        if (candidates.isEmpty()) {
            return new ConflictResolutionResult(Collections.emptySet(), Collections.emptyMap());
        }

        StickyState sticky = resolveStickyState(subjectId, candidates);
        Map<UUID, UUID> lostToMap = new HashMap<>();
        boolean cooldownActive = isCooldownActive(subjectId, policy);

        List<ExperimentDecisionInfo> filteredNew = filterNewCandidates(subjectId, candidates, sticky, cooldownActive,
                lostToMap);

        Map<String, ExperimentDecisionInfo> domainWinners = resolveBatchDomainWinners(filteredNew);
        List<ExperimentDecisionInfo> survivors = collectSurvivors(filteredNew, domainWinners, lostToMap);

        survivors.sort(Comparator.comparingInt(ExperimentDecisionInfo::priority).reversed()
                .thenComparing(Comparator.comparing(ExperimentDecisionInfo::bid).reversed())
                .thenComparing(ExperimentDecisionInfo::id));

        applyCapPolicy(subjectId, policy, survivors, lostToMap);

        return new ConflictResolutionResult(buildAllowedSet(sticky.ids(), survivors, lostToMap), lostToMap);
    }

    private boolean isCooldownActive(String subjectId, PolicyInfo policy) {
        if (policy.cooldownSeconds() <= 0) {
            return false;
        }
        Instant lastRelease = participationRepository.findReleaseTime(subjectId);
        return lastRelease != null && Instant.now().isBefore(lastRelease.plusSeconds(policy.cooldownSeconds()));
    }

    private List<ExperimentDecisionInfo> filterNewCandidates(
                                                             String subjectId,
                                                             List<ExperimentDecisionInfo> candidates,
                                                             StickyState sticky,
                                                             boolean cooldownActive,
                                                             Map<UUID, UUID> lostToMap) {
        List<ExperimentDecisionInfo> result = new ArrayList<>();
        for (ExperimentDecisionInfo exp : candidates) {
            if (sticky.ids().contains(exp.id())) {
                continue;
            }
            if (cooldownActive) {
                lostToMap.put(exp.id(), null);
                continue;
            }
            UUID externalWinnerId = findExternalDomainWinner(subjectId, exp);
            if (externalWinnerId != null) {
                lostToMap.put(exp.id(), externalWinnerId);
            } else {
                result.add(exp);
            }
        }
        return result;
    }

    private UUID findExternalDomainWinner(String subjectId, ExperimentDecisionInfo exp) {
        if (exp.conflictDomains() == null || exp.conflictDomains().isEmpty()) {
            return null;
        }
        return participationRepository.findActiveExperimentIdInAnyDomain(subjectId,
                exp.conflictDomains().toArray(new String[0]));
    }

    private Map<String, ExperimentDecisionInfo> resolveBatchDomainWinners(
                                                                          List<ExperimentDecisionInfo> candidates) {
        Map<String, ExperimentDecisionInfo> domainWinners = new HashMap<>();
        for (ExperimentDecisionInfo exp : candidates) {
            if (exp.conflictDomains() == null) {
                continue;
            }
            for (String domain : exp.conflictDomains()) {
                ExperimentDecisionInfo current = domainWinners.get(domain);
                if (current == null || isBetter(exp, current)) {
                    domainWinners.put(domain, exp);
                }
            }
        }
        return domainWinners;
    }

    private List<ExperimentDecisionInfo> collectSurvivors(
                                                          List<ExperimentDecisionInfo> candidates,
                                                          Map<String, ExperimentDecisionInfo> domainWinners,
                                                          Map<UUID, UUID> lostToMap) {
        List<ExperimentDecisionInfo> survivors = new ArrayList<>();
        for (ExperimentDecisionInfo exp : candidates) {
            UUID batchWinnerId = findBatchLoserWinner(exp, domainWinners);
            if (batchWinnerId != null) {
                lostToMap.put(exp.id(), batchWinnerId);
            } else {
                survivors.add(exp);
            }
        }
        return survivors;
    }

    private UUID findBatchLoserWinner(ExperimentDecisionInfo exp,
                                      Map<String, ExperimentDecisionInfo> domainWinners) {
        if (exp.conflictDomains() == null) {
            return null;
        }
        for (String domain : exp.conflictDomains()) {
            ExperimentDecisionInfo winner = domainWinners.get(domain);
            if (winner != null && !winner.id().equals(exp.id())) {
                return winner.id();
            }
        }
        return null;
    }

    private void applyCapPolicy(String subjectId,
                                PolicyInfo policy,
                                List<ExperimentDecisionInfo> survivors,
                                Map<UUID, UUID> lostToMap) {
        int activeCount = participationRepository.countActiveBySubjectId(subjectId);
        int availableSlots = Math.max(0, policy.maxConcurrentExperiments() - activeCount);

        for (int i = 0; i < survivors.size(); i++) {
            if (i >= availableSlots && !lostToMap.containsKey(survivors.get(i).id())) {
                lostToMap.put(survivors.get(i).id(), null);
            }
        }
    }

    private Set<UUID> buildAllowedSet(Set<UUID> stickyIds,
                                      List<ExperimentDecisionInfo> survivors,
                                      Map<UUID, UUID> lostToMap) {
        Set<UUID> allowedIds = new HashSet<>(stickyIds);
        for (ExperimentDecisionInfo exp : survivors) {
            if (!lostToMap.containsKey(exp.id())) {
                allowedIds.add(exp.id());
            }
        }
        return allowedIds;
    }

    private List<ExperimentDecisionInfo> collectRunningCandidates(List<String> flagKeys) {
        List<ExperimentDecisionInfo> candidates = new ArrayList<>();
        for (String key : flagKeys) {
            ExperimentDecisionInfo exp = decisionConfigCache.findRunningExperiment(key);
            if (exp != null && exp.status() == ExperimentStatus.RUNNING) {
                candidates.add(exp);
            }
        }
        return candidates;
    }

    private StickyState resolveStickyState(String subjectId, List<ExperimentDecisionInfo> candidates) {
        Set<UUID> stickyIds = new HashSet<>();
        Set<String> occupiedDomains = new HashSet<>();
        for (ExperimentDecisionInfo exp : candidates) {
            SubjectParticipation existing = participationRepository.findBySubjectIdAndExperimentId(subjectId, exp.id());
            if (existing != null && existing.getReleasedAt() == null) {
                stickyIds.add(exp.id());
                if (exp.conflictDomains() != null) {
                    occupiedDomains.addAll(exp.conflictDomains());
                }
            }
        }
        return new StickyState(stickyIds, occupiedDomains);
    }

    private boolean isBetter(ExperimentDecisionInfo candidate, ExperimentDecisionInfo current) {
        if (candidate.priority() > current.priority())
            return true;
        if (!candidate.priority().equals(current.priority()))
            return false;
        int bidCmp = candidate.bid().compareTo(current.bid());
        if (bidCmp != 0)
            return bidCmp > 0;
        return candidate.id().compareTo(current.id()) < 0;
    }

    private DecideResponse.FlagDecision decideForFlag(
                                                      String flagKey,
                                                      String subjectId,
                                                      Map<String, Object> attributes,
                                                      FlagDecisionInfo flag,
                                                      PolicyInfo policy,
                                                      ConflictResolutionResult resolution) {
        if (flag == null) {
            log.warn("Decide: unknown flagKey '{}', returning null value", flagKey);
            return buildDefault(flagKey, subjectId, null, Decision.Reason.DEFAULT, null);
        }

        Object defaultValue = valueTypeValidator.deserialize(flag.defaultValue(), flag.valueType());
        ExperimentDecisionInfo experiment = decisionConfigCache.findRunningExperiment(flagKey);

        if (experiment == null) {
            return buildDefault(flagKey, subjectId, defaultValue, Decision.Reason.DEFAULT, null);
        }

        if (experiment.status() == ExperimentStatus.ROLLBACK) {
            return buildRollbackDecision(flagKey, subjectId, experiment, flag, defaultValue);
        }

        return decideRunningExperiment(flagKey, subjectId, attributes, flag, policy, experiment, defaultValue,
                resolution);
    }

    private DecideResponse.FlagDecision buildDefault(
                                                     String flagKey,
                                                     String subjectId,
                                                     Object value,
                                                     Decision.Reason reason,
                                                     UUID lostToId) {
        String metadata = null;
        if (lostToId != null) {
            metadata = "{\"lost_to_experiment\": \"%s\"}".formatted(lostToId);
        } else if (reason == Decision.Reason.MAX_EXPERIMENTS) {
            metadata = "{\"reason\": \"quota_exhausted\"}";
        }

        var decision = Decision.builder()
                .subjectId(subjectId)
                .flagKey(flagKey)
                .value(value != null
                        ? String.valueOf(value)
                        : "")
                .reason(reason)
                .metadata(metadata)
                .build();
        decisionRepository.save(decision);
        decideDefaultCounter.increment();

        return DecideResponse.FlagDecision.builder()
                .value(value)
                .decisionId(decision.getId())
                .reason(reason)
                .build();
    }

    private DecideResponse.FlagDecision buildRollbackDecision(
                                                              String flagKey,
                                                              String subjectId,
                                                              ExperimentDecisionInfo experiment,
                                                              FlagDecisionInfo flag,
                                                              Object defaultValue) {
        VariantDecisionInfo controlVariant = experiment.variants().stream()
                .filter(VariantDecisionInfo::control)
                .findFirst()
                .orElse(null);

        if (controlVariant == null) {
            log.warn("Decide: ROLLBACK experiment {} has no control variant for flag '{}', returning default",
                    experiment.id(), flagKey);
            return buildDefault(flagKey, subjectId, defaultValue, Decision.Reason.ROLLBACK, null);
        }

        Object controlValue = valueTypeValidator.deserialize(controlVariant.value(), flag.valueType());

        var decision = Decision.builder()
                .subjectId(subjectId)
                .flagKey(flagKey)
                .experimentId(experiment.id())
                .variantId(controlVariant.id())
                .variantKey(controlVariant.key())
                .value(controlVariant.value())
                .reason(Decision.Reason.ROLLBACK)
                .build();
        decision = decisionRepository.save(decision);

        log.trace("Decide: ROLLBACK subject='{}', flag='{}', control='{}'", subjectId, flagKey, controlVariant.key());

        return DecideResponse.FlagDecision.builder()
                .value(controlValue)
                .decisionId(decision.getId())
                .experimentId(experiment.id())
                .variantKey(controlVariant.key())
                .reason(Decision.Reason.ROLLBACK)
                .build();
    }

    private DecideResponse.FlagDecision decideRunningExperiment(
                                                                String flagKey,
                                                                String subjectId,
                                                                Map<String, Object> attributes,
                                                                FlagDecisionInfo flag,
                                                                PolicyInfo policy,
                                                                ExperimentDecisionInfo experiment,
                                                                Object defaultValue,
                                                                ConflictResolutionResult resolution) {
        SubjectParticipation existing = participationRepository
                .findBySubjectIdAndExperimentId(subjectId, experiment.id());

        if (existing != null && existing.getReleasedAt() == null) {
            return buildStickyDecision(flagKey, subjectId, experiment, existing, flag);
        }

        if (!resolution.allowedIds().contains(experiment.id())) {
            Decision.Reason reason = resolveRejectionReason(subjectId, experiment, policy);
            UUID lostTo = resolution.lostToMap().get(experiment.id());
            return buildDefault(flagKey, subjectId, defaultValue, reason, lostTo);
        }

        if (!targetingEngine.evaluate(experiment.targetingRules(), attributes)) {
            return buildDefault(flagKey, subjectId, defaultValue, Decision.Reason.DEFAULT, null);
        }

        double percentage = MurmurHash3.percentage(experiment.salt(), subjectId);
        if (percentage >= experiment.trafficPercentage().doubleValue()) {
            return buildDefault(flagKey, subjectId, defaultValue, Decision.Reason.TRAFFIC_EXCLUDED, null);
        }

        return assignAndRecord(flagKey, subjectId, existing, experiment, flag, percentage, defaultValue);
    }

    private Decision.Reason resolveRejectionReason(String subjectId,
                                                   ExperimentDecisionInfo experiment,
                                                   PolicyInfo policy) {
        if (experiment.conflictDomains() != null && !experiment.conflictDomains().isEmpty()) {
            UUID existingDomainExpId = participationRepository.findActiveExperimentIdInAnyDomain(subjectId,
                    experiment.conflictDomains().toArray(new String[0]));
            if (existingDomainExpId != null) {
                return Decision.Reason.DOMAIN_CONFLICT;
            }
        }

        int activeCount = participationRepository.countActiveBySubjectId(subjectId);
        if (activeCount >= policy.maxConcurrentExperiments()) {
            return Decision.Reason.MAX_EXPERIMENTS;
        }

        if (policy.cooldownSeconds() > 0) {
            Instant lastRelease = participationRepository.findReleaseTime(subjectId);
            if (lastRelease != null) {
                Instant cooldownEnd = lastRelease.plusSeconds(policy.cooldownSeconds());
                if (Instant.now().isBefore(cooldownEnd)) {
                    return Decision.Reason.COOLDOWN;
                }
            }
        }

        return experiment.conflictDomains() != null && !experiment.conflictDomains().isEmpty()
                ? Decision.Reason.DOMAIN_CONFLICT
                : Decision.Reason.MAX_EXPERIMENTS;
    }

    private DecideResponse.FlagDecision assignAndRecord(
                                                        String flagKey,
                                                        String subjectId,
                                                        SubjectParticipation existing,
                                                        ExperimentDecisionInfo experiment,
                                                        FlagDecisionInfo flag,
                                                        double percentage,
                                                        Object defaultValue) {
        VariantDecisionInfo assigned = assignVariant(experiment, percentage);
        if (assigned == null) {
            log.warn("Decide: variant assignment failed for subject '{}', flag '{}', using default", subjectId, flagKey);
            return buildDefault(flagKey, subjectId, defaultValue, Decision.Reason.DEFAULT, null);
        }

        Object variantValue = valueTypeValidator.deserialize(assigned.value(), flag.valueType());

        if (existing == null) {
            recordParticipation(subjectId, experiment.id(), assigned.id());
        }

        return buildFlagDecision(flagKey, subjectId, experiment, assigned, variantValue);
    }

    private DecideResponse.FlagDecision buildStickyDecision(
                                                            String flagKey,
                                                            String subjectId,
                                                            ExperimentDecisionInfo experiment,
                                                            SubjectParticipation participation,
                                                            FlagDecisionInfo flag) {
        VariantDecisionInfo variant = experiment.variants().stream()
                .filter(v -> v.id().equals(participation.getVariantId()))
                .findFirst()
                .orElse(null);

        if (variant == null) {
            log.warn("Decide: sticky variant {} not found for subject '{}', flag '{}'",
                    participation.getVariantId(), subjectId, flagKey);
            Object defaultValue = valueTypeValidator.deserialize(flag.defaultValue(), flag.valueType());
            return buildDefault(flagKey, subjectId, defaultValue, Decision.Reason.DEFAULT, null);
        }

        Object variantValue = valueTypeValidator.deserialize(variant.value(), flag.valueType());
        return buildFlagDecision(flagKey, subjectId, experiment, variant, variantValue);
    }

    private DecideResponse.FlagDecision buildFlagDecision(
                                                          String flagKey,
                                                          String subjectId,
                                                          ExperimentDecisionInfo experiment,
                                                          VariantDecisionInfo variant,
                                                          Object variantValue) {
        var decision = Decision.builder()
                .subjectId(subjectId)
                .flagKey(flagKey)
                .experimentId(experiment.id())
                .variantId(variant.id())
                .variantKey(variant.key())
                .value(variant.value())
                .reason(Decision.Reason.EXPERIMENT)
                .build();
        decision = decisionRepository.save(decision);
        decideExperimentCounter.increment();

        return DecideResponse.FlagDecision.builder()
                .value(variantValue)
                .decisionId(decision.getId())
                .experimentId(experiment.id())
                .variantKey(variant.key())
                .reason(Decision.Reason.EXPERIMENT)
                .build();
    }

    private VariantDecisionInfo assignVariant(ExperimentDecisionInfo experiment, double percentage) {
        double trafficPercentage = experiment.trafficPercentage().doubleValue();
        double normalizedBucket = percentage / trafficPercentage;

        List<VariantDecisionInfo> variants = experiment.variants();
        if (variants.isEmpty()) {
            return null;
        }

        double cumulative = 0.0;
        for (VariantDecisionInfo variant : variants) {
            double normalizedWeight = variant.weight().doubleValue() / trafficPercentage;
            cumulative += normalizedWeight;
            if (normalizedBucket < cumulative) {
                return variant;
            }
        }

        return variants.getLast();
    }

    private void recordParticipation(String subjectId, UUID experimentId, UUID variantId) {
        try {
            if (!participationRepository.existsBySubjectIdAndExperimentId(subjectId, experimentId)) {
                var participation = SubjectParticipation.builder()
                        .subjectId(subjectId)
                        .experimentId(experimentId)
                        .variantId(variantId)
                        .build();
                participationRepository.save(participation);
            }
        } catch (Exception e) {
            log.warn("Failed to record participation for subject '{}', experiment '{}': {}", subjectId, experimentId,
                    e.getMessage());
        }
    }

    public Decision findById(UUID decisionId) {
        return decisionRepository.findById(decisionId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.DECISION_NOT_FOUND, decisionId.toString()));
    }

    private record StickyState(Set<UUID> ids, Set<String> domains) {}
}
