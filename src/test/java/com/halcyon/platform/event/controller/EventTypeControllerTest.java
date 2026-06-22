package com.halcyon.platform.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.event.dto.request.CreateEventTypeRequest;
import com.halcyon.platform.event.dto.request.UpdateEventTypeRequest;
import com.halcyon.platform.event.dto.response.EventTypeResponse;
import com.halcyon.platform.event.service.EventTypeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

@DisplayName("EventTypeController")
class EventTypeControllerTest {

    private EventTypeService service;
    private EventTypeController controller;

    @BeforeEach
    void setUp() {
        service = mock(EventTypeService.class);
        controller = new EventTypeController(service);
    }

    @Test
    @DisplayName("create → 201")
    void create() {
        var request = new CreateEventTypeRequest("click", "Click", null, null, false);
        var response = EventTypeResponse.builder().eventKey("click").build();
        when(service.create(request)).thenReturn(response);

        var result = controller.create(request);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("update → 200")
    void update() {
        var response = EventTypeResponse.builder().eventKey("click").build();
        when(service.update(eq("click"), any())).thenReturn(response);

        var result = controller.update("click", new UpdateEventTypeRequest("New", null, null, null, null));

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("getByKey → 200")
    void getByKey() {
        var response = EventTypeResponse.builder().eventKey("click").build();
        when(service.getByKey("click")).thenReturn(response);

        var result = controller.getByKey("click");

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("getAll → 200")
    void getAll() {
        when(service.getAll(any())).thenReturn(null);
        var pageRequest = new com.halcyon.platform.iam.dto.request.PageRequest();
        pageRequest.setPage(0);
        pageRequest.setSize(10);

        var result = controller.getAll(pageRequest);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
