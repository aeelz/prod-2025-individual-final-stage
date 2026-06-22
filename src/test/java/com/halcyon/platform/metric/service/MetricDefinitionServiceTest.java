package com.halcyon.platform.metric.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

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
import com.halcyon.platform.metric.dto.response.MetricResponse;
import com.halcyon.platform.metric.mapper.MetricMapper;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@DisplayName("MetricDefinitionService")
class MetricDefinitionServiceTest {

    private MetricDefinitionRepository repository;
    private EventTypeRepository eventTypeRepository;
    private ExperimentRepository experimentRepository;
    private MetricMapper metricMapper;
    private MetricDefinitionService service;

    @BeforeEach
    void setUp() {
        repository = mock(MetricDefinitionRepository.class);
        eventTypeRepository = mock(EventTypeRepository.class);
        experimentRepository = mock(ExperimentRepository.class);
        metricMapper = mock(MetricMapper.class);
        service = new MetricDefinitionService(repository, eventTypeRepository, experimentRepository, new ObjectMapper(),
                metricMapper);
    }

    private MetricDefinition buildMetric() {
        return MetricDefinition.builder()
                .id(UUID.randomUUID())
                .metricKey("ctr")
                .name("Test Metric")
                .aggregation("{\"type\":\"count\",\"event\":\"click\"}")
                .requiresExposure(true)
                .build();
    }

    private MetricResponse buildResponse(MetricDefinition m) {
        return MetricResponse.builder()
                .id(m.getId())
                .metricKey(m.getMetricKey())
                .name(m.getName())
                .requiresExposure(m.getRequiresExposure())
                .build();
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("duplicate key → METRIC_ALREADY_EXISTS")
        void duplicateKey_throws() {
            when(repository.existsByMetricKey("ctr")).thenReturn(true);

            var request = new CreateMetricRequest("ctr", "CTR", null,
                    java.util.Map.of("type", "count", "event", "click"), true);

            assertThatThrownBy(() -> service.create(request))
                    .isInstanceOf(ConflictException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.METRIC_ALREADY_EXISTS);
        }

        @Test
        @DisplayName("success → metric created")
        void success() {
            when(repository.existsByMetricKey("ctr")).thenReturn(false);
            when(eventTypeRepository.existsByEventKey("click")).thenReturn(true);
            when(repository.saveAndFlush(any())).thenAnswer(inv -> {
                MetricDefinition md = inv.getArgument(0);
                md.setId(UUID.randomUUID());
                return md;
            });
            when(metricMapper.toResponse(any())).thenAnswer(inv -> {
                MetricDefinition md = inv.getArgument(0);
                return buildResponse(md);
            });

            var request = new CreateMetricRequest("ctr", "CTR", "desc",
                    java.util.Map.of("type", "count", "event", "click"), true);
            MetricResponse response = service.create(request);

            assertThat(response).isNotNull();
            assertThat(response.getMetricKey()).isEqualTo("ctr");
            verify(repository).saveAndFlush(any(MetricDefinition.class));
        }

        @Test
        @DisplayName("non-existent event → EVENT_TYPE_NOT_FOUND")
        void unknownEvent_throws() {
            when(repository.existsByMetricKey("m")).thenReturn(false);
            when(eventTypeRepository.existsByEventKey("unknown")).thenReturn(false);

            var request = new CreateMetricRequest("m", "M", null,
                    java.util.Map.of("type", "count", "event", "unknown"), true);

            assertThatThrownBy(() -> service.create(request))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.EVENT_TYPE_NOT_FOUND);
        }

        @Test
        @DisplayName("invalid aggregation structure → INVALID_AGGREGATION_CONFIG")
        void invalidStructure_throws() {
            when(repository.existsByMetricKey("m")).thenReturn(false);

            var request = new CreateMetricRequest("m", "M", null,
                    java.util.Map.of("type", "count"), true); // missing 'event'

            assertThatThrownBy(() -> service.create(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_AGGREGATION_CONFIG);
        }

        @Test
        @DisplayName("missing type field → INVALID_AGGREGATION_CONFIG")
        void missingType_throws() {
            when(repository.existsByMetricKey("m")).thenReturn(false);

            var request = new CreateMetricRequest("m", "M", null,
                    java.util.Map.of("event", "click"), true); // missing 'type'

            assertThatThrownBy(() -> service.create(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_AGGREGATION_CONFIG);
        }

        @Test
        @DisplayName("unknown aggregation type → INVALID_AGGREGATION_CONFIG")
        void unknownType_throws() {
            when(repository.existsByMetricKey("m")).thenReturn(false);

            var request = new CreateMetricRequest("m", "M", null,
                    java.util.Map.of("type", "median", "event", "click"), true);

            assertThatThrownBy(() -> service.create(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_AGGREGATION_CONFIG);
        }

        @Test
        @DisplayName("null aggregation → INVALID_AGGREGATION_CONFIG")
        void nullAggregation_throws() {
            when(repository.existsByMetricKey("m")).thenReturn(false);

            var request = new CreateMetricRequest("m", "M", null, null, true);
            assertThatThrownBy(() -> service.create(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_AGGREGATION_CONFIG);
        }
    }

    @Nested
    @DisplayName("getByMetricKey")
    class GetByMetricKey {

        @Test
        @DisplayName("found → returns MetricResponse")
        void found() {
            MetricDefinition m = buildMetric();
            when(repository.findByMetricKey("ctr")).thenReturn(Optional.of(m));
            when(metricMapper.toResponse(any())).thenReturn(buildResponse(m));

            MetricResponse response = service.getByMetricKey("ctr");

            assertThat(response.getMetricKey()).isEqualTo("ctr");
        }

        @Test
        @DisplayName("not found → METRIC_NOT_FOUND")
        void notFound() {
            when(repository.findByMetricKey("x")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getByMetricKey("x"))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.METRIC_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("getAll")
    class GetAll {

        @Test
        @DisplayName("returns paginated list")
        void returnsPaginatedList() {
            MetricDefinition m = buildMetric();
            Page<MetricDefinition> page = new PageImpl<>(List.of(m));
            when(repository.findAll(any(PageRequest.class))).thenReturn(page);
            when(metricMapper.toResponse(any())).thenReturn(buildResponse(m));

            var result = service.getAll(PageRequest.of(0, 10));

            assertThat(result.content()).hasSize(1);
            assertThat(result.page()).isNotNull();
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        @DisplayName("not found → METRIC_NOT_FOUND")
        void notFound() {
            when(repository.findByMetricKey("x")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update("x",
                    new UpdateMetricRequest("n", null, null, null)))
                            .isInstanceOf(NotFoundException.class)
                            .extracting("errorCode").isEqualTo(ErrorCode.METRIC_NOT_FOUND);
        }

        @Test
        @DisplayName("update name → field changed")
        void updateName() {
            MetricDefinition m = buildMetric();
            when(repository.findByMetricKey("ctr")).thenReturn(Optional.of(m));
            when(repository.saveAndFlush(any())).thenReturn(m);
            when(metricMapper.toResponse(any())).thenReturn(buildResponse(m));

            service.update("ctr", new UpdateMetricRequest("New Name", null, null, null));

            assertThat(m.getName()).isEqualTo("New Name");
        }

        @Test
        @DisplayName("update description → field changed")
        void updateDescription() {
            MetricDefinition m = buildMetric();
            when(repository.findByMetricKey("ctr")).thenReturn(Optional.of(m));
            when(repository.saveAndFlush(any())).thenReturn(m);
            when(metricMapper.toResponse(any())).thenReturn(buildResponse(m));

            service.update("ctr", new UpdateMetricRequest(null, "New desc", null, null));

            assertThat(m.getDescription()).isEqualTo("New desc");
        }

        @Test
        @DisplayName("update requiresExposure → field changed")
        void updateRequiresExposure() {
            MetricDefinition m = buildMetric();
            m.setRequiresExposure(true);
            when(repository.findByMetricKey("ctr")).thenReturn(Optional.of(m));
            when(repository.saveAndFlush(any())).thenReturn(m);
            when(metricMapper.toResponse(any())).thenReturn(buildResponse(m));

            service.update("ctr", new UpdateMetricRequest(null, null, null, false));

            assertThat(m.getRequiresExposure()).isFalse();
        }

        @Test
        @DisplayName("null fields not overwritten")
        void nullFieldsPreserved() {
            MetricDefinition m = buildMetric();
            m.setName("Old");
            m.setDescription("Old desc");
            when(repository.findByMetricKey("ctr")).thenReturn(Optional.of(m));
            when(repository.saveAndFlush(any())).thenReturn(m);
            when(metricMapper.toResponse(any())).thenReturn(buildResponse(m));

            service.update("ctr", new UpdateMetricRequest(null, null, null, null));

            assertThat(m.getName()).isEqualTo("Old");
            assertThat(m.getDescription()).isEqualTo("Old desc");
        }

        @Test
        @DisplayName("aggregation update blocked when metric used in RUNNING experiment → METRIC_IN_USE")
        void aggregationUpdateBlocked_whenMetricInUse() {
            when(repository.findByMetricKey("ctr")).thenReturn(Optional.of(buildMetric()));
            when(experimentRepository.existsByMetricKeyAndStatus("ctr", ExperimentStatus.RUNNING))
                    .thenReturn(true);

            assertThatThrownBy(() -> service.update("ctr",
                    new UpdateMetricRequest(null, null, java.util.Map.of("type", "count", "event", "click"), null)))
                            .isInstanceOf(ConflictException.class)
                            .extracting("errorCode").isEqualTo(ErrorCode.METRIC_IN_USE);
        }

        @Test
        @DisplayName("aggregation update allowed when no RUNNING experiment uses metric")
        void aggregationUpdateAllowed_whenNotInUse() {
            MetricDefinition m = buildMetric();
            when(repository.findByMetricKey("ctr")).thenReturn(Optional.of(m));
            when(experimentRepository.existsByMetricKeyAndStatus("ctr", ExperimentStatus.RUNNING))
                    .thenReturn(false);
            when(eventTypeRepository.existsByEventKey("click")).thenReturn(true);
            when(repository.saveAndFlush(any())).thenReturn(m);
            when(metricMapper.toResponse(any())).thenReturn(buildResponse(m));

            assertThatCode(() -> service.update("ctr",
                    new UpdateMetricRequest(null, null, java.util.Map.of("type", "count", "event", "click"), null)))
                            .doesNotThrowAnyException();
        }
    }
}
