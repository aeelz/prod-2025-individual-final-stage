package com.halcyon.platform.metric.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.metric.domain.model.MetricDefinition;
import com.halcyon.platform.metric.dto.response.MetricResponse;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("MetricMapperImpl")
class MetricMapperTest {

    private MetricMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new MetricMapperImpl();
    }

    @Test
    @DisplayName("maps MetricDefinition → MetricResponse")
    void maps() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();

        MetricDefinition metric = MetricDefinition.builder()
                .id(id).metricKey("ctr")
                .name("Click-through Rate")
                .description("CTR metric")
                .aggregation("{\"type\":\"ratio\"}")
                .requiresExposure(true)
                .createdAt(now)
                .build();

        MetricResponse response = mapper.toResponse(metric);

        assertThat(response.getId()).isEqualTo(id);
        assertThat(response.getMetricKey()).isEqualTo("ctr");
        assertThat(response.getName()).isEqualTo("Click-through Rate");
        assertThat(response.getDescription()).isEqualTo("CTR metric");
        assertThat(response.getRequiresExposure()).isTrue();
        assertThat(response.getCreatedAt()).isEqualTo(now);
        assertThat(response.getAggregation()).isNull();
    }

    @Test
    @DisplayName("null → null")
    void nullInput() {
        assertThat(mapper.toResponse(null)).isNull();
    }
}
