package com.halcyon.platform.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.event.dto.request.EventBatchRequest;
import com.halcyon.platform.event.dto.response.EventBatchResponse;
import com.halcyon.platform.event.service.EventService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

@DisplayName("EventController")
class EventControllerTest {

    private EventService service;
    private EventController controller;

    @BeforeEach
    void setUp() {
        service = mock(EventService.class);
        controller = new EventController(service);
    }

    @Test
    @DisplayName("ingest → 200")
    void ingest() {
        var request = EventBatchRequest.builder().events(List.of()).build();
        var response = EventBatchResponse.builder().accepted(0).duplicates(0).rejected(0).errors(List.of()).build();
        when(service.ingestBatch(request)).thenReturn(response);

        var result = controller.ingest(request);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody().getAccepted()).isZero();
    }
}
