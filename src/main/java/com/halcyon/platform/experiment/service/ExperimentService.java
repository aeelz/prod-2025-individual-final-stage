package com.halcyon.platform.experiment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.dsl.service.TargetingEngine;
import com.halcyon.platform.experiment.domain.model.*;
import com.halcyon.platform.experiment.domain.repository.ExperimentRepository;
import com.halcyon.platform.experiment.domain.repository.ExperimentVersionRepository;
import com.halcyon.platform.experiment.domain.repository.GuardrailTriggerRepository;
import com.halcyon.platform.experiment.dto.request.*;
import com.halcyon.platform.experiment.dto.response.ExperimentListResponse;
import com.halcyon.platform.experiment.dto.response.ExperimentResponse;
import com.halcyon.platform.experiment.dto.response.ExperimentVersionResponse;
import com.halcyon.platform.experiment.dto.response.GuardrailTriggerResponse;
import com.halcyon.platform.experiment.mapper.ExperimentMapper;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.flag.service.FeatureFlagService;
import com.halcyon.platform.flag.service.ValueTypeValidator;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.UserService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ExperimentService {

    private final ExperimentRepository experimentRepository;
    private final ExperimentValidationService validationService;
    private final FeatureFlagService featureFlagService;
    private final UserService userService;
    private final TargetingEngine targetingEngine;
    private final ObjectMapper objectMapper;
    private final ValueTypeValidator valueTypeValidator;
    private final ExperimentMapper experimentMapper;
    private final ExperimentVersionRepository versionRepository;
    private final GuardrailTriggerRepository guardrailTriggerRepository;

    @Transactional
    public ExperimentResponse create(CreateExperimentRequest request, UserPrincipal principal) {
        FeatureFlag flag = featureFlagService.findByKey(request.flagKey());
        User owner = userService.findById(principal.id());

        validationService.validateVariants(request.variants(), request.trafficPercentage(), flag.getValueType());
        validationService.validateMetrics(request.metrics());
        validationService.validateGuardrails(request.guardrails());

        String rulesJson = serializeTargetingRules(request.targetingRules());
        targetingEngine.validateRules(rulesJson);

        Experiment experiment = Experiment.builder()
                .featureFlag(flag)
                .name(request.name())
                .description(request.description())
                .trafficPercentage(request.trafficPercentage())
                .conflictDomains(request.conflictDomains() != null
                        ? request.conflictDomains()
                        : new ArrayList<>())
                .priority(request.priority() != null
                        ? request.priority()
                        : 0)
                .bid(request.bid() != null
                        ? request.bid()
                        : BigDecimal.ZERO)
                .targetingRules(rulesJson)
                .owner(owner)
                .salt(UUID.randomUUID().toString().replace("-", ""))
                .build();

        addVariants(request.variants(), experiment);
        addMetrics(request.metrics(), experiment);
        addGuardrails(request.guardrails(), experiment);

        experiment = save(experiment);
        saveVersionSnapshot(experiment, owner);

        log.info(
                "Created experiment: id={}, name='{}', flagKey={}",
                experiment.getId(),
                experiment.getName(),
                experiment.getFeatureFlag().getKey());

        return toResponse(experiment);
    }

    private String serializeTargetingRules(Object rules) {
        if (rules == null)
            return null;
        try {
            return objectMapper.writeValueAsString(rules);
        } catch (JsonProcessingException e) {
            throw new BusinessException(
                    ErrorCode.INVALID_DSL_SYNTAX,
                    "Invalid targeting rules JSON: " + e.getMessage());
        }
    }

    private void addVariants(List<VariantRequest> variants, Experiment experiment) {
        for (VariantRequest vr : variants) {
            String serializedValue = valueTypeValidator.validateAndSerialize(vr.value(),
                    experiment.getFeatureFlag().getValueType());
            Variant variant = experimentMapper.toVariant(vr);
            variant.setValue(serializedValue);

            experiment.addVariant(variant);
        }
    }

    private void addMetrics(List<MetricRequest> metrics, Experiment experiment) {
        if (metrics != null) {
            for (MetricRequest mr : metrics) {
                ExperimentMetric metric = experimentMapper.toMetric(mr);
                experiment.addMetric(metric);
            }
        }
    }

    private void addGuardrails(List<GuardrailRequest> guardrails, Experiment experiment) {
        if (guardrails != null) {
            for (GuardrailRequest gr : guardrails) {
                Guardrail guardrail = experimentMapper.toGuardrail(gr);
                experiment.addGuardrail(guardrail);
            }
        }
    }

    public ExperimentResponse toResponse(Experiment experiment) {
        return experimentMapper.toExperimentResponse(
                experiment,
                experiment.getFeatureFlag().getValueType(),
                valueTypeValidator,
                objectMapper);
    }

    public Experiment save(Experiment experiment) {
        return experimentRepository.save(experiment);
    }

    private void saveVersionSnapshot(Experiment experiment, User changedBy) {
        try {
            ExperimentResponse response = toResponse(experiment);
            String snapshot = objectMapper.writeValueAsString(response);

            var version = ExperimentVersion.builder()
                    .experiment(experiment)
                    .version(experiment.getVersion())
                    .configSnapshot(snapshot)
                    .changedBy(changedBy)
                    .build();

            versionRepository.save(version);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize experiment version snapshot: {}", e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public ExperimentResponse getById(UUID experimentId) {
        Experiment experiment = findById(experimentId);
        return toResponse(experiment);
    }

    public Experiment findById(UUID experimentId) {
        return experimentRepository.findById(experimentId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.EXPERIMENT_NOT_FOUND, experimentId.toString()));
    }

    @Transactional(readOnly = true)
    public ExperimentListResponse getAll(
                                         ExperimentSearchRequest searchRequest,
                                         Pageable pageable) {
        String search = searchRequest.search();
        String searchPattern = (search != null && !search.isBlank())
                ? "%" + search + "%"
                : null;

        Page<Experiment> page = experimentRepository.findAllFiltered(
                searchRequest.flagKey(),
                searchRequest.statusAsEnum(),
                searchPattern,
                pageable);

        return ExperimentListResponse.of(page.map(this::toResponse));
    }

    @Transactional
    public ExperimentResponse update(UUID experimentId, UpdateExperimentRequest request, UserPrincipal principal) {
        Experiment experiment = findById(experimentId);
        validateExperimentIsEditable(experiment);

        if (request.name() != null) {
            experiment.setName(request.name());
        }

        if (request.description() != null) {
            experiment.setDescription(request.description());
        }

        if (request.trafficPercentage() != null) {
            experiment.setTrafficPercentage(request.trafficPercentage());
        }

        if (request.conflictDomains() != null) {
            experiment.setConflictDomains(request.conflictDomains());
        }

        if (request.priority() != null) {
            experiment.setPriority(request.priority());
        }

        if (request.bid() != null) {
            experiment.setBid(request.bid());
        }

        if (request.targetingRules() != null) {
            String rulesJson = serializeTargetingRules(request.targetingRules());
            targetingEngine.validateRules(rulesJson);

            experiment.setTargetingRules(rulesJson);
        }

        updateVariants(request, experiment);
        updateMetrics(request, experiment);
        updateGuardrails(request, experiment);

        if (request.trafficPercentage() != null && request.variants() == null) {
            validationService.validateVariantWeightSum(
                    experiment.getVariants(), experiment.getTrafficPercentage());
        }

        experiment.setVersion(experiment.getVersion() + 1);
        experiment = save(experiment);

        User changedBy = userService.findById(principal.id());
        saveVersionSnapshot(experiment, changedBy);

        log.info("Updated experiment: id={}, version={}", experiment.getId(), experiment.getVersion());

        return toResponse(experiment);
    }

    private void validateExperimentIsEditable(Experiment experiment) {
        if (!experiment.getStatus().isEditable()) {
            throw new BusinessException(
                    ErrorCode.CANNOT_MODIFY_EXPERIMENT,
                    "Cannot modify experiment in status '%s'. Only DRAFT/REJECTED experiments can be edited"
                            .formatted(experiment.getStatus()));
        }
    }

    private void updateVariants(UpdateExperimentRequest request, Experiment experiment) {
        if (request.variants() != null) {
            validationService.validateVariants(
                    request.variants(),
                    request.trafficPercentage() != null
                            ? request.trafficPercentage()
                            : experiment.getTrafficPercentage(),
                    experiment.getFeatureFlag().getValueType());

            experiment.getVariants().clear();
            addVariants(request.variants(), experiment);
        }
    }

    private void updateMetrics(UpdateExperimentRequest request, Experiment experiment) {
        if (request.metrics() != null) {
            validationService.validateMetrics(request.metrics());
            experiment.getMetrics().clear();

            addMetrics(request.metrics(), experiment);
        }
    }

    private void updateGuardrails(UpdateExperimentRequest request, Experiment experiment) {
        if (request.guardrails() != null) {
            validationService.validateGuardrails(request.guardrails());
            experiment.getGuardrails().clear();
            addGuardrails(request.guardrails(), experiment);
        }
    }

    @Transactional(readOnly = true)
    public List<ExperimentVersionResponse> getVersionHistory(UUID experimentId) {
        findById(experimentId);

        return versionRepository.findByExperimentIdOrderByVersionAsc(experimentId)
                .stream()
                .map(v -> {
                    Object snapshot;

                    try {
                        snapshot = objectMapper.readTree(v.getConfigSnapshot());
                    } catch (JsonProcessingException e) {
                        snapshot = v.getConfigSnapshot();
                    }

                    return new ExperimentVersionResponse(
                            v.getId(),
                            v.getExperiment().getId(),
                            v.getVersion(),
                            snapshot,
                            v.getChangedBy().getId(),
                            v.getChangedAt());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<GuardrailTriggerResponse> getGuardrailTriggers(UUID experimentId) {
        findById(experimentId);

        return guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(experimentId)
                .stream()
                .map(t -> new GuardrailTriggerResponse(
                        t.getId(),
                        t.getExperimentId(),
                        t.getGuardrailId(),
                        t.getMetricKey(),
                        t.getThreshold(),
                        t.getWindowSeconds(),
                        t.getActualValue(),
                        t.getAction().name(),
                        t.getTriggeredAt()))
                .toList();
    }

    @Transactional
    public void delete(UUID experimentId) {
        Experiment experiment = findById(experimentId);
        validateExperimentIsEditable(experiment);

        guardrailTriggerRepository.deleteByExperimentId(experimentId);
        versionRepository.deleteByExperimentId(experimentId);
        experimentRepository.delete(experiment);
        log.info("Deleted experiment: id={}", experimentId);
    }
}
