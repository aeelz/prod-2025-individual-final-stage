package com.halcyon.platform.metric.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ConflictException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.event.domain.repository.EventTypeRepository;
import com.halcyon.platform.experiment.domain.repository.ExperimentRepository;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.metric.domain.model.MetricDefinition;
import com.halcyon.platform.metric.domain.repository.MetricDefinitionRepository;
import com.halcyon.platform.metric.dto.request.CreateMetricRequest;
import com.halcyon.platform.metric.dto.request.UpdateMetricRequest;
import com.halcyon.platform.metric.dto.response.MetricListResponse;
import com.halcyon.platform.metric.dto.response.MetricResponse;
import com.halcyon.platform.metric.mapper.MetricMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class MetricDefinitionService {

    private final MetricDefinitionRepository metricDefinitionRepository;
    private final EventTypeRepository eventTypeRepository;
    private final ExperimentRepository experimentRepository;
    private final ObjectMapper objectMapper;
    private final MetricMapper metricMapper;

    @Transactional
    public MetricResponse create(CreateMetricRequest request) {
        if (metricDefinitionRepository.existsByMetricKey(request.metricKey())) {
            throw new ConflictException(ErrorCode.METRIC_ALREADY_EXISTS, request.metricKey());
        }

        validateAggregation(request.aggregation());

        var metric = MetricDefinition.builder()
                .metricKey(request.metricKey())
                .name(request.name())
                .description(request.description())
                .aggregation(toJson(request.aggregation()))
                .requiresExposure(request.requiresExposure() != null
                        ? request.requiresExposure()
                        : true)
                .build();

        return toResponse(metricDefinitionRepository.saveAndFlush(metric));
    }

    private void validateAggregation(Object aggregationObj) {
        if (aggregationObj == null) {
            throw new BusinessException(ErrorCode.INVALID_AGGREGATION_CONFIG, "Aggregation config is required");
        }

        try {
            JsonNode aggregation = objectMapper.valueToTree(aggregationObj);

            if (!aggregation.has("type")) {
                throw new BusinessException(ErrorCode.INVALID_AGGREGATION_CONFIG,
                        "Missing required aggregation field: type. Allowed values: count, ratio, average");
            }

            String type = aggregation.get("type").asText();

            switch (type) {
                case "count" -> validateEvent(aggregation, "event");
                case "ratio" -> {
                    validateEvent(aggregation, "numerator_event");
                    validateEvent(aggregation, "denominator_event");
                }
                case "average" -> {
                    validateEvent(aggregation, "event");
                    validateAverageField(aggregation);
                }
                default -> throw new BusinessException(ErrorCode.INVALID_AGGREGATION_CONFIG,
                        "Unknown aggregation type: '" + type + "'. Allowed values: count, ratio, average");
            }
        } catch (BusinessException | NotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INVALID_AGGREGATION_CONFIG, "Invalid aggregation config format");
        }
    }

    private void validateEvent(JsonNode aggregation, String fieldName) {
        if (!aggregation.has(fieldName)) {
            throw new BusinessException(ErrorCode.INVALID_AGGREGATION_CONFIG,
                    "Missing required aggregation field: " + fieldName);
        }
        String eventKey = aggregation.get(fieldName).asText();
        if (!eventTypeRepository.existsByEventKey(eventKey)) {
            throw new NotFoundException(ErrorCode.EVENT_TYPE_NOT_FOUND, eventKey);
        }
    }

    private void validateAverageField(JsonNode aggregation) {
        if (!aggregation.has("field")) {
            throw new BusinessException(ErrorCode.INVALID_AGGREGATION_CONFIG,
                    "Missing required aggregation field: field");
        }

        String eventKey = aggregation.get("event").asText();
        String fieldName = aggregation.get("field").asText();

        var eventType = eventTypeRepository.findByEventKey(eventKey)
                .orElseThrow(() -> new NotFoundException(ErrorCode.EVENT_TYPE_NOT_FOUND, eventKey));

        String requiredFields = eventType.getRequiredFields();
        if (requiredFields == null || requiredFields.isBlank()) {
            log.debug("Event '{}' has no required fields declared; skipping field '{}' validation", eventKey, fieldName);
            return;
        }

        try {
            JsonNode fields = objectMapper.readTree(requiredFields);
            if (!fields.isArray() || fields.isEmpty()) {
                log.debug("Event '{}' required_fields is empty; skipping field '{}' validation", eventKey, fieldName);
                return;
            }

            for (JsonNode field : fields) {
                if (fieldName.equals(field.path("name").asText(null))) {
                    return;
                }
            }

            throw new BusinessException(ErrorCode.INVALID_AGGREGATION_CONFIG,
                    "Field '" + fieldName + "' is not declared in required fields of event '" + eventKey +
                            "'. Declare it in the event type first.");
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Cannot parse required_fields JSON for event '{}': {}", eventKey, e.getMessage());
        }
    }

    @Transactional
    public MetricResponse update(String metricKey, UpdateMetricRequest request) {
        MetricDefinition metric = findByMetricKey(metricKey);

        if (request.aggregation() != null &&
                experimentRepository.existsByMetricKeyAndStatus(metricKey, ExperimentStatus.RUNNING)) {
            throw new ConflictException(ErrorCode.METRIC_IN_USE, metricKey);
        }

        if (request.name() != null) {
            metric.setName(request.name());
        }

        if (request.description() != null) {
            metric.setDescription(request.description());
        }

        if (request.aggregation() != null) {
            validateAggregation(request.aggregation());
            metric.setAggregation(toJson(request.aggregation()));
        }

        if (request.requiresExposure() != null) {
            metric.setRequiresExposure(request.requiresExposure());
        }

        return toResponse(metricDefinitionRepository.saveAndFlush(metric));
    }

    private String toJson(Object obj) {
        if (obj == null) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.INVALID_AGGREGATION_CONFIG,
                    "Failed to serialize aggregation config: " + e.getOriginalMessage());
        }
    }

    private MetricResponse toResponse(MetricDefinition metric) {
        Object aggregation;
        try {
            aggregation = objectMapper.readTree(metric.getAggregation());
        } catch (JsonProcessingException ignored) {
            aggregation = metric.getAggregation();
        }

        MetricResponse response = metricMapper.toResponse(metric);
        response.setAggregation(aggregation);
        return response;
    }

    @Transactional(readOnly = true)
    public MetricResponse getByMetricKey(String metricKey) {
        return toResponse(findByMetricKey(metricKey));
    }

    private MetricDefinition findByMetricKey(String metricKey) {
        return metricDefinitionRepository.findByMetricKey(metricKey)
                .orElseThrow(() -> new NotFoundException(ErrorCode.METRIC_NOT_FOUND, metricKey));
    }

    @Transactional(readOnly = true)
    public MetricListResponse getAll(Pageable pageable) {
        Page<MetricResponse> page = metricDefinitionRepository.findAll(pageable)
                .map(this::toResponse);
        return MetricListResponse.of(page);
    }
}
