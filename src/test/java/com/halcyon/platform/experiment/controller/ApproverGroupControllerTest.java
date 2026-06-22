package com.halcyon.platform.experiment.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.halcyon.platform.experiment.dto.request.UpsertApproverGroupRequest;
import com.halcyon.platform.experiment.dto.response.ApproverGroupResponse;
import com.halcyon.platform.experiment.service.ApproverGroupService;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

@DisplayName("ApproverGroupController")
class ApproverGroupControllerTest {

    private ApproverGroupService service;
    private ApproverGroupController controller;

    private final UUID experimenterId = UUID.randomUUID();
    private final UUID memberId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = mock(ApproverGroupService.class);
        controller = new ApproverGroupController(service);
    }

    private ApproverGroupResponse dummyResponse() {
        return new ApproverGroupResponse(UUID.randomUUID(), experimenterId, 1, Set.of(), null);
    }

    @Test
    @DisplayName("upsert → 200")
    void upsert() {
        when(service.upsert(eq(experimenterId), any())).thenReturn(dummyResponse());
        var result = controller.upsert(experimenterId,
                new UpsertApproverGroupRequest(1, Set.of(memberId)));
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("get → 200")
    void get() {
        when(service.getByExperimenterId(experimenterId)).thenReturn(dummyResponse());
        var result = controller.get(experimenterId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("delete → 204")
    void delete() {
        var result = controller.delete(experimenterId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(service).delete(experimenterId);
    }

    @Test
    @DisplayName("addMember → 200")
    void addMember() {
        when(service.addMember(experimenterId, memberId)).thenReturn(dummyResponse());
        var result = controller.addMember(experimenterId, memberId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("removeMember → 200")
    void removeMember() {
        when(service.removeMember(experimenterId, memberId)).thenReturn(dummyResponse());
        var result = controller.removeMember(experimenterId, memberId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
