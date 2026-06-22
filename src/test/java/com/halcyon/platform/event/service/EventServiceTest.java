package com.halcyon.platform.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.decide.domain.model.Decision;
import com.halcyon.platform.decide.service.DecisionService;
import com.halcyon.platform.event.domain.model.EventType;
import com.halcyon.platform.event.domain.repository.EventAuditLogRepository;
import com.halcyon.platform.event.domain.repository.EventRepository;
import com.halcyon.platform.event.domain.repository.EventTypeRepository;
import com.halcyon.platform.event.dto.request.EventBatchRequest;
import com.halcyon.platform.event.dto.response.EventBatchResponse;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("EventService")
class EventServiceTest {

    private EventTypeRepository eventTypeRepository;
    private EventRepository eventRepository;
    private EventAuditLogRepository auditLogRepository;
    private DecisionService decisionService;
    private EventService service;

    @BeforeEach
    void setUp() {
        eventTypeRepository = mock(EventTypeRepository.class);
        eventRepository = mock(EventRepository.class);
        auditLogRepository = mock(EventAuditLogRepository.class);
        decisionService = mock(DecisionService.class);
        ObjectMapper objectMapper = new ObjectMapper();
        service = new EventService(eventTypeRepository, eventRepository, auditLogRepository, decisionService,
                objectMapper, new SimpleMeterRegistry());
    }

    private EventType activeEventType() {
        return EventType.builder()
                .id(UUID.randomUUID())
                .eventKey("click")
                .name("click")
                .isActive(true)
                .requireExposure(false)
                .build();
    }

    private Decision decision() {
        return Decision.builder()
                .id(UUID.randomUUID())
                .subjectId("user-1")
                .flagKey("btn_color")
                .value("red")
                .reason(Decision.Reason.EXPERIMENT)
                .experimentId(UUID.randomUUID())
                .variantId(UUID.randomUUID())
                .build();
    }

    private EventBatchRequest.EventItem item(String eventTypeKey, UUID decisionId) {
        return EventBatchRequest.EventItem.builder()
                .eventId(UUID.randomUUID())
                .eventTypeKey(eventTypeKey)
                .subjectId("user-1")
                .decisionId(decisionId)
                .timestamp(Instant.now())
                .build();
    }

    @Nested
    @DisplayName("ingestBatch")
    class IngestBatch {

        @Test
        @DisplayName("одно валидное событие → accepted=1")
        void singleValid() {
            Decision d = decision();
            EventType et = activeEventType();

            when(eventTypeRepository.findByEventKey("click")).thenReturn(Optional.of(et));
            when(eventRepository.existsByEventId(any())).thenReturn(false);
            when(decisionService.findById(d.getId())).thenReturn(d);
            when(eventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            EventBatchRequest request = EventBatchRequest.builder()
                    .events(List.of(item("click", d.getId())))
                    .build();

            EventBatchResponse response = service.ingestBatch(request);

            assertThat(response.getAccepted()).isEqualTo(1);
            assertThat(response.getDuplicates()).isZero();
            assertThat(response.getRejected()).isZero();
            assertThat(response.getErrors()).isEmpty();
        }

        @Test
        @DisplayName("неизвестный тип события → rejected=1")
        void unknownEventType() {
            when(eventTypeRepository.findByEventKey("unknown")).thenReturn(Optional.empty());

            EventBatchRequest request = EventBatchRequest.builder()
                    .events(List.of(item("unknown", UUID.randomUUID())))
                    .build();

            EventBatchResponse response = service.ingestBatch(request);

            assertThat(response.getRejected()).isEqualTo(1);
            assertThat(response.getErrors()).hasSize(1);
            assertThat(response.getErrors().getFirst().getReason()).contains("Unknown event type");
        }

        @Test
        @DisplayName("неактивный тип события → rejected=1")
        void inactiveEventType_rejected() {
            EventType inactive = activeEventType();
            inactive.setIsActive(false);
            when(eventTypeRepository.findByEventKey("click")).thenReturn(Optional.of(inactive));

            EventBatchRequest request = EventBatchRequest.builder()
                    .events(List.of(item("click", UUID.randomUUID())))
                    .build();

            EventBatchResponse response = service.ingestBatch(request);

            assertThat(response.getRejected()).isEqualTo(1);
            assertThat(response.getErrors().getFirst().getReason()).contains("not active");
        }

        @Test
        @DisplayName("дубликат по eventId → duplicates=1")
        void duplicateEvent() {
            EventType et = activeEventType();
            when(eventTypeRepository.findByEventKey("click")).thenReturn(Optional.of(et));
            when(eventRepository.existsByEventId(any())).thenReturn(true);

            EventBatchRequest request = EventBatchRequest.builder()
                    .events(List.of(item("click", UUID.randomUUID())))
                    .build();

            EventBatchResponse response = service.ingestBatch(request);

            assertThat(response.getDuplicates()).isEqualTo(1);
            assertThat(response.getAccepted()).isZero();
        }

        @Test
        @DisplayName("decision не найден → rejected=1")
        void decisionNotFound() {
            UUID decisionId = UUID.randomUUID();
            EventType et = activeEventType();

            when(eventTypeRepository.findByEventKey("click")).thenReturn(Optional.of(et));
            when(eventRepository.existsByEventId(any())).thenReturn(false);
            when(decisionService.findById(decisionId)).thenThrow(new NotFoundException(
                    com.halcyon.platform.common.infrastructure.web.exception.ErrorCode.DECISION_NOT_FOUND,
                    decisionId.toString()));

            EventBatchRequest request = EventBatchRequest.builder()
                    .events(List.of(item("click", decisionId)))
                    .build();

            EventBatchResponse response = service.ingestBatch(request);

            assertThat(response.getRejected()).isEqualTo(1);
            assertThat(response.getErrors().getFirst().getReason()).contains("Decision not found");
        }

        @Test
        @DisplayName("пакет из нескольких событий: 1 принято, 1 дубликат, 1 отклонено")
        void mixedBatch() {
            Decision d = decision();
            EventType et = activeEventType();

            UUID eventId1 = UUID.randomUUID();
            UUID eventId2 = UUID.randomUUID();
            UUID eventId3 = UUID.randomUUID();

            EventBatchRequest.EventItem valid = EventBatchRequest.EventItem.builder()
                    .eventId(eventId1).eventTypeKey("click").subjectId("u1")
                    .decisionId(d.getId()).timestamp(Instant.now()).build();
            EventBatchRequest.EventItem dup = EventBatchRequest.EventItem.builder()
                    .eventId(eventId2).eventTypeKey("click").subjectId("u1")
                    .decisionId(d.getId()).timestamp(Instant.now()).build();
            EventBatchRequest.EventItem bad = EventBatchRequest.EventItem.builder()
                    .eventId(eventId3).eventTypeKey("unknown_type").subjectId("u1")
                    .decisionId(d.getId()).timestamp(Instant.now()).build();

            when(eventTypeRepository.findByEventKey("click")).thenReturn(Optional.of(et));
            when(eventTypeRepository.findByEventKey("unknown_type")).thenReturn(Optional.empty());
            when(eventRepository.existsByEventId(eventId1)).thenReturn(false);
            when(eventRepository.existsByEventId(eventId2)).thenReturn(true);
            when(decisionService.findById(d.getId())).thenReturn(d);
            when(eventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            EventBatchResponse response = service.ingestBatch(EventBatchRequest.builder()
                    .events(List.of(valid, dup, bad)).build());

            assertThat(response.getAccepted()).isEqualTo(1);
            assertThat(response.getDuplicates()).isEqualTo(1);
            assertThat(response.getRejected()).isEqualTo(1);
        }

        @Test
        @DisplayName("exposure-событие → retroactively confirms exposure")
        void exposureEvent_confirmsExposure() {
            Decision d = decision();
            EventType et = EventType.builder()
                    .id(UUID.randomUUID()).eventKey("exposure").name("Exposure")
                    .isActive(true).requireExposure(false).build();

            when(eventTypeRepository.findByEventKey("exposure")).thenReturn(Optional.of(et));
            when(eventRepository.existsByEventId(any())).thenReturn(false);
            when(decisionService.findById(d.getId())).thenReturn(d);
            when(eventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(eventRepository.confirmExposureByDecisionId(d.getId())).thenReturn(3);

            EventBatchRequest request = EventBatchRequest.builder()
                    .events(List.of(item("exposure", d.getId())))
                    .build();

            service.ingestBatch(request);

            verify(eventRepository).confirmExposureByDecisionId(d.getId());
        }

        @Test
        @DisplayName("событие с requireExposure=true: exposure уже есть → confirmed=true")
        void requireExposure_exposureExists() {
            Decision d = decision();
            EventType et = EventType.builder()
                    .id(UUID.randomUUID()).eventKey("click").name("Click")
                    .isActive(true).requireExposure(true).build();

            when(eventTypeRepository.findByEventKey("click")).thenReturn(Optional.of(et));
            when(eventRepository.existsByEventId(any())).thenReturn(false);
            when(decisionService.findById(d.getId())).thenReturn(d);
            when(eventRepository.existsByEventTypeAndDecisionId("exposure", d.getId())).thenReturn(true);
            when(eventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            service.ingestBatch(EventBatchRequest.builder()
                    .events(List.of(item("click", d.getId()))).build());

            verify(eventRepository).existsByEventTypeAndDecisionId("exposure", d.getId());
        }

        @Test
        @DisplayName("missing required fields → rejected")
        void missingRequiredFields() {
            Decision d = decision();
            EventType et = EventType.builder()
                    .id(UUID.randomUUID()).eventKey("purchase").name("Purchase")
                    .isActive(true).requireExposure(false)
                    .requiredFields("[{\"name\":\"amount\"}]")
                    .build();

            EventBatchRequest.EventItem noProps = EventBatchRequest.EventItem.builder()
                    .eventId(UUID.randomUUID()).eventTypeKey("purchase").subjectId("u1")
                    .decisionId(d.getId()).timestamp(Instant.now())
                    .properties(Map.of("screen", "checkout"))
                    .build();

            when(eventTypeRepository.findByEventKey("purchase")).thenReturn(Optional.of(et));
            when(eventRepository.existsByEventId(any())).thenReturn(false);

            EventBatchResponse response = service.ingestBatch(EventBatchRequest.builder()
                    .events(List.of(noProps)).build());

            assertThat(response.getRejected()).isEqualTo(1);
            assertThat(response.getErrors().getFirst().getReason()).contains("Missing required fields");
        }

        @Test
        @DisplayName("required fields present → accepted")
        void requiredFieldsPresent() {
            Decision d = decision();
            EventType et = EventType.builder()
                    .id(UUID.randomUUID()).eventKey("purchase").name("Purchase")
                    .isActive(true).requireExposure(false)
                    .requiredFields("[{\"name\":\"amount\"}]")
                    .build();

            EventBatchRequest.EventItem withProps = EventBatchRequest.EventItem.builder()
                    .eventId(UUID.randomUUID()).eventTypeKey("purchase").subjectId("u1")
                    .decisionId(d.getId()).timestamp(Instant.now())
                    .properties(Map.of("amount", 99.5))
                    .build();

            when(eventTypeRepository.findByEventKey("purchase")).thenReturn(Optional.of(et));
            when(eventRepository.existsByEventId(any())).thenReturn(false);
            when(decisionService.findById(d.getId())).thenReturn(d);
            when(eventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            EventBatchResponse response = service.ingestBatch(EventBatchRequest.builder()
                    .events(List.of(withProps)).build());

            assertThat(response.getAccepted()).isEqualTo(1);
        }
    }
}
