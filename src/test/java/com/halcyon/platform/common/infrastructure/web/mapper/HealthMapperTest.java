package com.halcyon.platform.common.infrastructure.web.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.common.infrastructure.web.dto.HealthResponse;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.CompositeHealth;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthComponent;
import org.springframework.boot.actuate.health.Status;

@DisplayName("HealthMapper")
class HealthMapperTest {

    private HealthMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new HealthMapper() {};
        mapper.appName = "test-app";
    }

    @Nested
    @DisplayName("toResponse")
    class ToResponse {

        @Test
        @DisplayName("null → returns null")
        void nullInput() {
            assertThat(mapper.toResponse(null)).isNull();
        }

        @Test
        @DisplayName("simple Health → maps status and app")
        void simpleHealth() {
            Health health = Health.up().build();
            HealthResponse response = mapper.toResponse(health);

            assertThat(response.getStatus()).isEqualTo("UP");
            assertThat(response.getApp()).isEqualTo("test-app");
            assertThat(response.getTimestamp()).isNotNull();
            assertThat(response.getComponents()).isNull();
        }

        @Test
        @DisplayName("CompositeHealth → maps components")
        void compositeHealth() {
            Health db = Health.up().withDetail("database", "PostgreSQL").build();

            CompositeHealth composite = mock(CompositeHealth.class);
            when(composite.getStatus()).thenReturn(Status.UP);
            when(composite.getComponents()).thenReturn(Map.of("db", db));

            HealthResponse response = mapper.toResponse(composite);

            assertThat(response.getStatus()).isEqualTo("UP");
            assertThat(response.getComponents()).containsKey("db");
            assertThat(response.getComponents().get("db").getStatus()).isEqualTo("UP");
            assertThat(response.getComponents().get("db").getDetails()).containsEntry("database", "PostgreSQL");
        }
    }

    @Nested
    @DisplayName("extractDetails")
    class ExtractDetails {

        @Test
        @DisplayName("Health instance → returns details")
        void healthInstance() {
            Health health = Health.up().withDetail("key", "val").build();
            Map<String, Object> details = mapper.extractDetails(health);

            assertThat(details).containsEntry("key", "val");
        }

        @Test
        @DisplayName("non-Health instance → returns empty map")
        void nonHealth() {
            HealthComponent component = mock(HealthComponent.class);
            Map<String, Object> details = mapper.extractDetails(component);

            assertThat(details).isEmpty();
        }
    }
}
