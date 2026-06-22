package com.halcyon.platform.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.common.infrastructure.web.exception.ConflictException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.event.domain.model.EventType;
import com.halcyon.platform.event.domain.repository.EventTypeRepository;
import com.halcyon.platform.event.dto.request.CreateEventTypeRequest;
import com.halcyon.platform.event.dto.request.UpdateEventTypeRequest;
import com.halcyon.platform.event.dto.response.EventTypeResponse;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("EventTypeService")
class EventTypeServiceTest {

    private EventTypeRepository repository;
    private EventTypeService service;

    @BeforeEach
    void setUp() {
        repository = mock(EventTypeRepository.class);
        service = new EventTypeService(repository, new ObjectMapper());
    }

    private EventType buildEventType(String key) {
        return EventType.builder()
                .id(UUID.randomUUID())
                .eventKey(key)
                .name(key)
                .isActive(true)
                .requireExposure(false)
                .build();
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("ключ уже существует → EVENT_TYPE_ALREADY_EXISTS")
        void duplicateKey_throws() {
            when(repository.existsByEventKey("click")).thenReturn(true);
            var request = new CreateEventTypeRequest("click", "Click", null, null, null);

            assertThatThrownBy(() -> service.create(request))
                    .isInstanceOf(ConflictException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.EVENT_TYPE_ALREADY_EXISTS);
        }

        @Test
        @DisplayName("успех → создаёт EventType")
        void success() {
            when(repository.existsByEventKey("click")).thenReturn(false);
            when(repository.saveAndFlush(any())).thenAnswer(inv -> {
                EventType et = inv.getArgument(0);
                et.setId(UUID.randomUUID());
                return et;
            });

            var request = new CreateEventTypeRequest("click", "Click", "Click event", null, false);
            EventTypeResponse response = service.create(request);

            assertThat(response).isNotNull();
            assertThat(response.getEventKey()).isEqualTo("click");
            assertThat(response.getIsActive()).isTrue();
            verify(repository).saveAndFlush(any(EventType.class));
        }

        @Test
        @DisplayName("requiresExposure=null → defaults to false")
        void defaultRequiresExposure() {
            when(repository.existsByEventKey("ev")).thenReturn(false);
            when(repository.saveAndFlush(any())).thenAnswer(inv -> {
                EventType et = inv.getArgument(0);
                et.setId(UUID.randomUUID());
                return et;
            });

            var request = new CreateEventTypeRequest("ev", "Ev", null, null, null);
            EventTypeResponse response = service.create(request);

            assertThat(response.getRequiresExposure()).isFalse();
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        @DisplayName("не найден → EVENT_TYPE_NOT_FOUND")
        void notFound() {
            when(repository.findByEventKey("x")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update("x",
                    new UpdateEventTypeRequest("n", null, null, null, null)))
                            .isInstanceOf(NotFoundException.class)
                            .extracting("errorCode").isEqualTo(ErrorCode.EVENT_TYPE_NOT_FOUND);
        }

        @Test
        @DisplayName("обновление name → поле изменено")
        void updateName() {
            EventType et = buildEventType("click");
            when(repository.findByEventKey("click")).thenReturn(Optional.of(et));
            when(repository.saveAndFlush(any())).thenReturn(et);

            service.update("click", new UpdateEventTypeRequest("New Name", null, null, null, null));

            assertThat(et.getName()).isEqualTo("New Name");
        }

        @Test
        @DisplayName("deactivate event type → isActive=false")
        void deactivate() {
            EventType et = buildEventType("click");
            when(repository.findByEventKey("click")).thenReturn(Optional.of(et));
            when(repository.saveAndFlush(any())).thenReturn(et);

            service.update("click", new UpdateEventTypeRequest(null, null, null, null, false));

            assertThat(et.getIsActive()).isFalse();
        }

        @Test
        @DisplayName("null поля не перезаписывают существующие")
        void nullFields_preserved() {
            EventType et = buildEventType("click");
            et.setDescription("old desc");
            when(repository.findByEventKey("click")).thenReturn(Optional.of(et));
            when(repository.saveAndFlush(any())).thenReturn(et);

            service.update("click", new UpdateEventTypeRequest(null, null, null, null, null));

            assertThat(et.getDescription()).isEqualTo("old desc");
        }
    }

    @Nested
    @DisplayName("update edge cases")
    class UpdateEdgeCases {

        @Test
        @DisplayName("update description → field changed")
        void updateDescription() {
            EventType et = buildEventType("click");
            when(repository.findByEventKey("click")).thenReturn(Optional.of(et));
            when(repository.saveAndFlush(any())).thenReturn(et);

            service.update("click", new UpdateEventTypeRequest(null, "new desc", null, null, null));

            assertThat(et.getDescription()).isEqualTo("new desc");
        }

        @Test
        @DisplayName("update requiredFields → JSON serialized")
        void updateRequiredFields() {
            EventType et = buildEventType("click");
            when(repository.findByEventKey("click")).thenReturn(Optional.of(et));
            when(repository.saveAndFlush(any())).thenReturn(et);

            java.util.Map<String, String> fields = java.util.Map.of("user_id", "string");
            service.update("click", new UpdateEventTypeRequest(null, null, fields, null, null));

            assertThat(et.getRequiredFields()).isNotNull();
        }

        @Test
        @DisplayName("update requiresExposure → field changed")
        void updateRequiresExposure() {
            EventType et = buildEventType("click");
            when(repository.findByEventKey("click")).thenReturn(Optional.of(et));
            when(repository.saveAndFlush(any())).thenReturn(et);

            service.update("click", new UpdateEventTypeRequest(null, null, null, true, null));

            assertThat(et.getRequireExposure()).isTrue();
        }
    }

    @Nested
    @DisplayName("create with options")
    class CreateWithOptions {

        @Test
        @DisplayName("with requiredFields → JSON serialized")
        void withRequiredFields() {
            when(repository.existsByEventKey("purchase")).thenReturn(false);
            when(repository.saveAndFlush(any())).thenAnswer(inv -> {
                EventType et = inv.getArgument(0);
                et.setId(UUID.randomUUID());
                return et;
            });

            var fields = java.util.Map.of("amount", "number");
            var request = new CreateEventTypeRequest("purchase", "Purchase", null, fields, true);
            EventTypeResponse response = service.create(request);

            assertThat(response.getRequiresExposure()).isTrue();
        }
    }

    @Nested
    @DisplayName("getAll")
    class GetAll {

        @Test
        @DisplayName("returns paginated results")
        void returnsPaginated() {
            when(repository.findAll(any(org.springframework.data.domain.Pageable.class)))
                    .thenReturn(org.springframework.data.domain.Page.empty());

            var result = service.getAll(org.springframework.data.domain.PageRequest.of(0, 10));

            assertThat(result).isNotNull();
        }
    }

    @Nested
    @DisplayName("getByKey")
    class GetByKey {

        @Test
        @DisplayName("найден → возвращает EventTypeResponse")
        void found() {
            EventType et = buildEventType("click");
            when(repository.findByEventKey("click")).thenReturn(Optional.of(et));

            EventTypeResponse response = service.getByKey("click");

            assertThat(response.getEventKey()).isEqualTo("click");
        }

        @Test
        @DisplayName("не найден → EVENT_TYPE_NOT_FOUND")
        void notFound() {
            when(repository.findByEventKey("x")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getByKey("x"))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.EVENT_TYPE_NOT_FOUND);
        }
    }
}
