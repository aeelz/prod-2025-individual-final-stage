package com.halcyon.platform.event.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.decide.domain.model.Decision;
import com.halcyon.platform.decide.service.DecisionService;
import com.halcyon.platform.event.domain.model.Event;
import com.halcyon.platform.event.domain.model.EventAuditLog;
import com.halcyon.platform.event.domain.model.EventType;
import com.halcyon.platform.event.domain.repository.EventAuditLogRepository;
import com.halcyon.platform.event.domain.repository.EventRepository;
import com.halcyon.platform.event.domain.repository.EventTypeRepository;
import com.halcyon.platform.event.dto.request.EventBatchRequest;
import com.halcyon.platform.event.dto.response.EventBatchResponse;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class EventService {

    private final EventTypeRepository eventTypeRepository;
    private final EventRepository eventRepository;
    private final EventAuditLogRepository auditLogRepository;
    private final DecisionService decisionService;
    private final ObjectMapper objectMapper;

    private final Counter eventsAcceptedCounter;
    private final Counter eventsDuplicateCounter;
    private final Counter eventsRejectedCounter;

    private static final String EXPOSURE_EVENT_KEY = "exposure";

    public EventService(
                        EventTypeRepository eventTypeRepository,
                        EventRepository eventRepository,
                        EventAuditLogRepository auditLogRepository,
                        DecisionService decisionService,
                        ObjectMapper objectMapper,
                        MeterRegistry meterRegistry) {
        this.eventTypeRepository = eventTypeRepository;
        this.eventRepository = eventRepository;
        this.auditLogRepository = auditLogRepository;
        this.decisionService = decisionService;
        this.objectMapper = objectMapper;

        this.eventsAcceptedCounter = Counter.builder("halcyon.events.ingested")
                .tag("outcome", "accepted")
                .description("Events accepted")
                .register(meterRegistry);
        this.eventsDuplicateCounter = Counter.builder("halcyon.events.ingested")
                .tag("outcome", "duplicate")
                .description("Duplicate events")
                .register(meterRegistry);
        this.eventsRejectedCounter = Counter.builder("halcyon.events.ingested")
                .tag("outcome", "rejected")
                .description("Rejected events")
                .register(meterRegistry);
    }

    @Transactional
    public EventBatchResponse ingestBatch(EventBatchRequest request) {
        int accepted = 0;
        int duplicates = 0;
        int rejected = 0;
        List<EventBatchResponse.EventError> errors = new ArrayList<>();

        List<EventBatchRequest.EventItem> items = request.getEvents();

        for (int i = 0; i < items.size(); i++) {
            EventBatchRequest.EventItem item = items.get(i);
            IngestOutcome outcome = ingestSingle(item);

            switch (outcome.status()) {
                case ACCEPTED -> {
                    accepted++;
                    eventsAcceptedCounter.increment();
                }
                case DUPLICATE -> {
                    duplicates++;
                    eventsDuplicateCounter.increment();
                }
                case REJECTED -> {
                    rejected++;
                    eventsRejectedCounter.increment();
                    errors.add(EventBatchResponse.EventError.builder()
                            .index(i)
                            .eventId(item.getEventId() != null
                                    ? item.getEventId().toString()
                                    : null)
                            .reason(outcome.reason())
                            .build());
                }
            }
        }

        return EventBatchResponse.builder()
                .accepted(accepted)
                .duplicates(duplicates)
                .rejected(rejected)
                .errors(errors)
                .build();
    }

    private IngestOutcome ingestSingle(EventBatchRequest.EventItem item) {
        Optional<EventType> typeOpt = eventTypeRepository.findByEventKey(item.getEventTypeKey());

        Decision decision;
        try {
            decision = decisionService.findById(item.getDecisionId());
        } catch (NotFoundException e) {
            IngestOutcome outcome = IngestOutcome.rejected("Decision not found: " + item.getDecisionId());
            saveAuditLog(item, null, outcome);
            return outcome;
        }

        if (typeOpt.isEmpty()) {
            IngestOutcome outcome = IngestOutcome.rejected("Unknown event type: " + item.getEventTypeKey());
            saveAuditLog(item, decision.getExperimentId(), outcome);
            return outcome;
        }

        EventType eventType = typeOpt.get();
        if (!Boolean.TRUE.equals(eventType.getIsActive())) {
            IngestOutcome outcome = IngestOutcome.rejected("Event type is not active: " + item.getEventTypeKey());
            saveAuditLog(item, decision.getExperimentId(), outcome);
            return outcome;
        }

        if (eventRepository.existsByEventId(item.getEventId())) {
            IngestOutcome outcome = IngestOutcome.duplicate();
            saveAuditLog(item, decision.getExperimentId(), outcome);
            return outcome;
        }

        if (eventType.getRequiredFields() != null) {
            if (!areValidRequiredFields(eventType.getRequiredFields(), item.getProperties())) {
                IngestOutcome outcome = IngestOutcome.rejected(
                        "Missing required fields for event type: " + item.getEventTypeKey());
                saveAuditLog(item, decision.getExperimentId(), outcome);
                return outcome;
            }
        }

        Event event = buildEvent(item, decision, eventType);
        eventRepository.save(event);

        if (EXPOSURE_EVENT_KEY.equals(item.getEventTypeKey())) {
            int updated = eventRepository.confirmExposureByDecisionId(decision.getId());
            if (updated > 0) {
                log.debug("Retroactively confirmed exposure for {} events on decision {}", updated, decision.getId());
            }
        }

        IngestOutcome outcome = IngestOutcome.accepted();
        saveAuditLog(item, decision.getExperimentId(), outcome);
        return outcome;
    }

    private void saveAuditLog(EventBatchRequest.EventItem item, UUID experimentId, IngestOutcome outcome) {
        try {
            EventAuditLog auditLog = EventAuditLog.builder()
                    .experimentId(experimentId)
                    .eventId(item.getEventId())
                    .eventTypeKey(item.getEventTypeKey())
                    .subjectId(item.getSubjectId())
                    .outcome(outcome.status().name())
                    .reason(outcome.reason())
                    .build();
            auditLogRepository.save(auditLog);
        } catch (Exception e) {
            log.warn("Failed to save audit log: {}", e.getMessage());
        }
    }

    private boolean areValidRequiredFields(String requiredFieldsJson, Map<String, Object> properties) {
        if (properties == null)
            properties = Collections.emptyMap();

        try {
            JsonNode fields = objectMapper.readTree(requiredFieldsJson);
            if (!fields.isArray())
                return true;

            for (JsonNode field : fields) {
                String fieldName = field.has("name")
                        ? field.get("name").asText()
                        : null;
                if (fieldName != null && !properties.containsKey(fieldName)) {
                    log.debug("Missing required field: '{}'", fieldName);
                    return false;
                }
            }

            return true;
        } catch (JsonProcessingException e) {
            log.warn("Failed to parse requiredFields: {}", e.getMessage());
            return true;
        }
    }

    private Event buildEvent(EventBatchRequest.EventItem item, Decision decision, EventType eventType) {
        boolean exposureConfirmed = false;
        if (Boolean.TRUE.equals(eventType.getRequireExposure())) {
            exposureConfirmed = eventRepository.existsByEventTypeAndDecisionId(EXPOSURE_EVENT_KEY, decision.getId());
        }

        return Event.builder()
                .eventId(item.getEventId())
                .eventType(item.getEventTypeKey())
                .subjectId(item.getSubjectId())
                .decisionId(decision.getId())
                .properties(serializeProperties(item.getProperties()))
                .eventTimestamp(item.getTimestamp())
                .exposureConfirmed(exposureConfirmed)
                .experimentId(decision.getExperimentId())
                .variantId(decision.getVariantId())
                .build();
    }

    private String serializeProperties(Map<String, Object> properties) {
        if (properties == null || properties.isEmpty()) {
            return null;
        }

        try {
            return objectMapper.writeValueAsString(properties);
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize properties: {}", e.getMessage());
            return null;
        }
    }

    private enum IngestStatus {

        ACCEPTED,
        DUPLICATE,
        REJECTED
    }

    private record IngestOutcome(IngestStatus status, String reason) {

        static IngestOutcome accepted() {
            return new IngestOutcome(IngestStatus.ACCEPTED, null);
        }

        static IngestOutcome duplicate() {
            return new IngestOutcome(IngestStatus.DUPLICATE, "Duplicate event");
        }

        static IngestOutcome rejected(String reason) {
            return new IngestOutcome(IngestStatus.REJECTED, reason);
        }
    }
}
