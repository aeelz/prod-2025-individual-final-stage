package com.halcyon.platform.decide.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.decide.dto.request.DecideRequest;
import com.halcyon.platform.decide.dto.response.DecideResponse;
import com.halcyon.platform.decide.service.DecisionService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

@DisplayName("DecisionController")
class DecisionControllerTest {

    private DecisionService service;
    private DecisionController controller;

    @BeforeEach
    void setUp() {
        service = mock(DecisionService.class);
        controller = new DecisionController(service);
    }

    @Test
    @DisplayName("decide → 200")
    void decide() {
        var request = new DecideRequest("user-1", Map.of(), List.of("btn_color"));
        var response = new DecideResponse(Map.of());
        when(service.decide(request)).thenReturn(response);

        var result = controller.decide(request);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
