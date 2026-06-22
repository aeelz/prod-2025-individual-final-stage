package com.halcyon.platform.flag.service;

import com.halcyon.platform.common.infrastructure.web.exception.ConflictException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.decide.cache.DecisionConfigCache;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.flag.domain.repository.FeatureFlagRepository;
import com.halcyon.platform.flag.dto.request.CreateFeatureFlagRequest;
import com.halcyon.platform.flag.dto.request.UpdateFeatureFlagRequest;
import com.halcyon.platform.flag.dto.response.FeatureFlagListResponse;
import com.halcyon.platform.flag.dto.response.FeatureFlagResponse;
import com.halcyon.platform.flag.mapper.FeatureFlagMapper;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class FeatureFlagService {

    private final FeatureFlagRepository featureFlagRepository;
    private final FeatureFlagMapper featureFlagMapper;
    private final ValueTypeValidator valueTypeValidator;
    private final UserService userService;
    private final DecisionConfigCache decisionConfigCache;

    @Transactional
    public FeatureFlagResponse create(CreateFeatureFlagRequest request, UserPrincipal principal) {
        if (featureFlagRepository.existsByKey(request.flagKey())) {
            throw new ConflictException(ErrorCode.FLAG_KEY_ALREADY_CREATED, request.flagKey());
        }

        FeatureFlag featureFlag = buildFeatureFlag(request, principal);
        featureFlag = featureFlagRepository.saveAndFlush(featureFlag);

        log.info("Created feature flag: key={}, type={}", featureFlag.getKey(), featureFlag.getValueType());
        return toResponse(featureFlag);
    }

    private FeatureFlag buildFeatureFlag(CreateFeatureFlagRequest request, UserPrincipal principal) {
        User owner = userService.findById(principal.id());

        String serializedValue = valueTypeValidator.validateAndSerialize(
                request.defaultValue(), request.valueTypeAsEnum());

        return FeatureFlag.builder()
                .key(request.flagKey())
                .valueType(request.valueTypeAsEnum())
                .defaultValue(serializedValue)
                .description(request.description())
                .owner(owner)
                .build();
    }

    private FeatureFlagResponse toResponse(FeatureFlag featureFlag) {
        FeatureFlagResponse response = featureFlagMapper.toResponse(featureFlag);
        response.setDefaultValue(
                valueTypeValidator.deserialize(featureFlag.getDefaultValue(), featureFlag.getValueType()));
        return response;
    }

    public FeatureFlagResponse getByKey(String key) {
        return toResponse(findByKey(key));
    }

    public FeatureFlag findByKey(String key) {
        return featureFlagRepository.findByKey(key)
                .orElseThrow(() -> new NotFoundException(ErrorCode.FLAG_NOT_FOUND, key));
    }

    @Transactional(readOnly = true)
    public FeatureFlagListResponse getAll(String search, Pageable pageable) {
        String searchPattern = (search != null && !search.isBlank())
                ? "%" + search + "%"
                : null;

        Page<FeatureFlag> page = featureFlagRepository.findAllWithSearch(searchPattern, pageable);
        return FeatureFlagListResponse.of(page.map(this::toResponse));
    }

    @Transactional
    public FeatureFlagResponse updateDefaultValue(String flagKey, UpdateFeatureFlagRequest request) {
        FeatureFlag flag = findByKey(flagKey);
        String serialized = valueTypeValidator.validateAndSerialize(
                request.defaultValue(), flag.getValueType());

        flag.setDefaultValue(serialized);
        flag = featureFlagRepository.saveAndFlush(flag);

        decisionConfigCache.evictFlag(flagKey);
        log.info("Updated default value: key={}, value={}", flag.getKey(), flag.getDefaultValue());
        return toResponse(flag);
    }
}
