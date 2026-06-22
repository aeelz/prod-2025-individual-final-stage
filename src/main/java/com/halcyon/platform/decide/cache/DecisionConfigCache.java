package com.halcyon.platform.decide.cache;

import com.halcyon.platform.decide.domain.repository.ParticipationPolicyRepository;
import com.halcyon.platform.experiment.domain.repository.ExperimentRepository;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.flag.domain.repository.FeatureFlagRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class DecisionConfigCache {

    private static final int DEFAULT_MAX_CONCURRENT = 5;
    private static final int DEFAULT_COOLDOWN_SECONDS = 0;

    private final FeatureFlagRepository flagRepository;
    private final ExperimentRepository experimentRepository;
    private final ParticipationPolicyRepository policyRepository;

    @Cacheable(cacheNames = "decide:flags", key = "#flagKey", unless = "#result == null")
    @Transactional(readOnly = true)
    public FlagDecisionInfo findFlag(String flagKey) {
        return flagRepository.findByKey(flagKey)
                .map(f -> new FlagDecisionInfo(f.getId(), f.getKey(), f.getDefaultValue(), f.getValueType()))
                .orElse(null);
    }

    @Cacheable(cacheNames = "decide:experiments", key = "#flagKey", unless = "#result == null")
    @Transactional(readOnly = true)
    public ExperimentDecisionInfo findRunningExperiment(String flagKey) {
        return experimentRepository
                .findFirstByFlagKeyAndStatusIn(flagKey,
                        List.of(ExperimentStatus.RUNNING, ExperimentStatus.ROLLBACK))
                .map(e -> new ExperimentDecisionInfo(
                        e.getId(),
                        e.getStatus(),
                        e.getTrafficPercentage(),
                        e.getConflictDomains(),
                        e.getPriority(),
                        e.getBid(),
                        e.getSalt(),
                        e.getTargetingRules(),
                        e.getVariants().stream()
                                .map(v -> new VariantDecisionInfo(
                                        v.getId(), v.getKey(), v.getValue(), v.getWeight(), v.isControl()))
                                .toList()))
                .orElse(null);
    }

    @Cacheable(cacheNames = "decide:policy")
    @Transactional(readOnly = true)
    public PolicyInfo loadPolicy() {
        return policyRepository.findByIsGlobalTrue()
                .map(p -> new PolicyInfo(p.getMaxConcurrentExperiments(), p.getCooldownSeconds()))
                .orElse(new PolicyInfo(DEFAULT_MAX_CONCURRENT, DEFAULT_COOLDOWN_SECONDS));
    }

    @CacheEvict(cacheNames = "decide:flags", key = "#flagKey")
    public void evictFlag(String flagKey) {
        log.debug("Evicted flag cache: {}", flagKey);
    }

    @CacheEvict(cacheNames = "decide:experiments", key = "#flagKey")
    public void evictExperiment(String flagKey) {
        log.debug("Evicted experiment cache: {}", flagKey);
    }

    @CacheEvict(cacheNames = "decide:policy", allEntries = true)
    public void evictPolicy() {
        log.debug("Evicted policy cache");
    }
}
