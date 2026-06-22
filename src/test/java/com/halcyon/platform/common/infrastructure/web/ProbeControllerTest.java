package com.halcyon.platform.common.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.common.infrastructure.web.dto.HealthResponse;
import com.halcyon.platform.common.infrastructure.web.mapper.HealthMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@DisplayName("ProbeController")
class ProbeControllerTest {

    private HealthEndpoint healthEndpoint;
    private HealthMapper healthMapper;
    private ProbeController controller;

    @BeforeEach
    void setUp() {
        healthEndpoint = mock(HealthEndpoint.class);
        healthMapper = mock(HealthMapper.class);
        controller = new ProbeController(healthEndpoint, healthMapper);
    }

    @Test
    @DisplayName("health UP → 200")
    void healthUp() {
        Health health = Health.up().build();
        when(healthEndpoint.healthForPath("liveness")).thenReturn(health);
        when(healthMapper.toResponse(health)).thenReturn(
                HealthResponse.builder().status("UP").app("test").build());

        ResponseEntity<HealthResponse> response = controller.health();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(response.getBody());
        assertThat(response.getBody().getStatus()).isEqualTo("UP");
    }

    @Test
    @DisplayName("health DOWN → 503")
    void healthDown() {
        Health health = Health.down().build();
        when(healthEndpoint.healthForPath("liveness")).thenReturn(health);
        when(healthMapper.toResponse(health)).thenReturn(
                HealthResponse.builder().status("DOWN").app("test").build());

        ResponseEntity<HealthResponse> response = controller.health();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    @DisplayName("ready UP → 200")
    void readyUp() {
        Health health = Health.up().build();
        when(healthEndpoint.healthForPath("readiness")).thenReturn(health);
        when(healthMapper.toResponse(health)).thenReturn(
                HealthResponse.builder().status("UP").app("test").build());

        ResponseEntity<HealthResponse> response = controller.ready();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("ready DOWN → 503")
    void readyDown() {
        Health health = Health.down().build();
        when(healthEndpoint.healthForPath("readiness")).thenReturn(health);
        when(healthMapper.toResponse(health)).thenReturn(
                HealthResponse.builder().status("DOWN").app("test").build());

        ResponseEntity<HealthResponse> response = controller.ready();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
