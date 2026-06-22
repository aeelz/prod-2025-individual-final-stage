package com.halcyon.platform.decide.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.decide.dto.request.UpsertParticipationPolicyRequest;
import com.halcyon.platform.decide.dto.response.ParticipationPolicyResponse;
import com.halcyon.platform.decide.service.ParticipationPolicyService;
import java.util.UUID;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

@DisplayName("ParticipationPolicyController")
class ParticipationPolicyControllerTest {

    private ParticipationPolicyService service;
    private ParticipationPolicyController controller;

    @BeforeEach
    void setUp() {
        service = mock(ParticipationPolicyService.class);
        controller = new ParticipationPolicyController(service);
    }

    @Test
    @DisplayName("get → 200")
    void get() {
        var response = new ParticipationPolicyResponse(UUID.randomUUID(), 5, 0, true, null);
        when(service.get()).thenReturn(response);

        var result = controller.get();

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(result.getBody());
        assertThat(result.getBody().maxConcurrentExperiments()).isEqualTo(5);
    }

    @Test
    @DisplayName("upsert → 200")
    void upsert() {
        var request = new UpsertParticipationPolicyRequest(3, 60);
        var response = new ParticipationPolicyResponse(UUID.randomUUID(), 3, 60, true, null);
        when(service.upsert(request)).thenReturn(response);

        var result = controller.upsert(request);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(result.getBody());
        assertThat(result.getBody().maxConcurrentExperiments()).isEqualTo(3);
    }
}
