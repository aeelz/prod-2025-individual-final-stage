package com.halcyon.platform.metric.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.metric.dto.request.CreateMetricRequest;
import com.halcyon.platform.metric.dto.request.UpdateMetricRequest;
import com.halcyon.platform.metric.dto.response.MetricResponse;
import com.halcyon.platform.metric.service.MetricDefinitionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

@DisplayName("MetricController")
class MetricControllerTest {

    private MetricDefinitionService service;
    private MetricController controller;

    @BeforeEach
    void setUp() {
        service = mock(MetricDefinitionService.class);
        controller = new MetricController(service);
    }

    @Test
    @DisplayName("create → 201")
    void create() {
        var request = new CreateMetricRequest("ctr", "CTR", null, "{}", true);
        var response = MetricResponse.builder().metricKey("ctr").build();
        when(service.create(request)).thenReturn(response);

        var result = controller.create(request);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("update → 200")
    void update() {
        var response = MetricResponse.builder().metricKey("ctr").build();
        when(service.update(eq("ctr"), any())).thenReturn(response);

        var result = controller.update("ctr", new UpdateMetricRequest("New", null, null, null));

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("getByKey → 200")
    void getByKey() {
        var response = MetricResponse.builder().metricKey("ctr").build();
        when(service.getByMetricKey("ctr")).thenReturn(response);

        var result = controller.getByKey("ctr");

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
