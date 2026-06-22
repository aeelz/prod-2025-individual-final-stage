package com.halcyon.platform.decide.service;

import com.halcyon.platform.decide.cache.DecisionConfigCache;
import com.halcyon.platform.decide.domain.model.ParticipationPolicy;
import com.halcyon.platform.decide.domain.repository.ParticipationPolicyRepository;
import com.halcyon.platform.decide.dto.request.UpsertParticipationPolicyRequest;
import com.halcyon.platform.decide.dto.response.ParticipationPolicyResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ParticipationPolicyService {

    private final ParticipationPolicyRepository policyRepository;
    private final DecisionConfigCache decisionConfigCache;

    @Transactional(readOnly = true)
    public ParticipationPolicyResponse get() {
        ParticipationPolicy policy = policyRepository.findByIsGlobalTrue()
                .orElseGet(() -> ParticipationPolicy.builder().build());
        return toResponse(policy);
    }

    private ParticipationPolicyResponse toResponse(ParticipationPolicy policy) {
        return new ParticipationPolicyResponse(
                policy.getId(),
                policy.getMaxConcurrentExperiments(),
                policy.getCooldownSeconds(),
                policy.getIsGlobal(),
                policy.getCreatedAt());
    }

    @Transactional
    public ParticipationPolicyResponse upsert(UpsertParticipationPolicyRequest request) {
        ParticipationPolicy policy = policyRepository.findByIsGlobalTrue()
                .orElseGet(() -> ParticipationPolicy.builder().isGlobal(true).build());

        policy.setMaxConcurrentExperiments(request.maxConcurrentExperiments());
        policy.setCooldownSeconds(request.cooldownSeconds());

        policy = policyRepository.save(policy);
        decisionConfigCache.evictPolicy();
        log.info("Participation policy updated: maxConcurrent={}, cooldownSeconds={}",
                request.maxConcurrentExperiments(), request.cooldownSeconds());

        return toResponse(policy);
    }
}
