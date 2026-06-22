package com.halcyon.platform.event.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.common.infrastructure.web.exception.ConflictException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.event.domain.model.EventType;
import com.halcyon.platform.event.domain.repository.EventTypeRepository;
import com.halcyon.platform.event.dto.request.CreateEventTypeRequest;
import com.halcyon.platform.event.dto.request.UpdateEventTypeRequest;
import com.halcyon.platform.event.dto.response.EventTypeListResponse;
import com.halcyon.platform.event.dto.response.EventTypeResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class EventTypeService {

    private final EventTypeRepository eventTypeRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public EventTypeResponse create(CreateEventTypeRequest request) {
        if (eventTypeRepository.existsByEventKey(request.eventKey())) {
            throw new ConflictException(ErrorCode.EVENT_TYPE_ALREADY_EXISTS, request.eventKey());
        }

        var eventType = EventType.builder()
                .eventKey(request.eventKey())
                .name(request.name())
                .description(request.description())
                .requiredFields(toJson(request.requiredFields()))
                .requireExposure(request.requiresExposure() != null
                        ? request.requiresExposure()
                        : false)
                .isActive(true)
                .build();

        return toResponse(eventTypeRepository.saveAndFlush(eventType));
    }

    @Transactional
    public EventTypeResponse update(String eventKey, UpdateEventTypeRequest request) {
        EventType eventType = findByKey(eventKey);

        if (request.name() != null) {
            eventType.setName(request.name());
        }
        if (request.description() != null) {
            eventType.setDescription(request.description());
        }
        if (request.requiredFields() != null) {
            eventType.setRequiredFields(toJson(request.requiredFields()));
        }
        if (request.requiresExposure() != null) {
            eventType.setRequireExposure(request.requiresExposure());
        }
        if (request.isActive() != null) {
            eventType.setIsActive(request.isActive());
        }

        return toResponse(eventTypeRepository.saveAndFlush(eventType));
    }

    @Transactional(readOnly = true)
    public EventTypeResponse getByKey(String eventKey) {
        return toResponse(findByKey(eventKey));
    }

    @Transactional(readOnly = true)
    public EventTypeListResponse getAll(Pageable pageable) {
        Page<EventTypeResponse> page = eventTypeRepository.findAll(pageable)
                .map(this::toResponse);
        return EventTypeListResponse.of(page);
    }

    private EventType findByKey(String eventKey) {
        return eventTypeRepository.findByEventKey(eventKey)
                .orElseThrow(() -> new NotFoundException(ErrorCode.EVENT_TYPE_NOT_FOUND, eventKey));
    }

    private EventTypeResponse toResponse(EventType eventType) {
        return EventTypeResponse.builder()
                .id(eventType.getId())
                .eventKey(eventType.getEventKey())
                .name(eventType.getName())
                .description(eventType.getDescription())
                .requiredFields(readRequiredFields(eventType.getRequiredFields()))
                .requiresExposure(eventType.getRequireExposure())
                .isActive(eventType.getIsActive())
                .createdAt(eventType.getCreatedAt())
                .updatedAt(eventType.getUpdatedAt())
                .build();
    }

    private Object readRequiredFields(String requiredFieldsStr) {
        if (requiredFieldsStr != null) {
            try {
                return objectMapper.readTree(requiredFieldsStr);
            } catch (JsonProcessingException ignored) {
                return requiredFieldsStr;
            }
        }

        return null;
    }

    private String toJson(Object obj) {
        if (obj == null) {
            return null;
        }

        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            return obj.toString();
        }
    }
}
