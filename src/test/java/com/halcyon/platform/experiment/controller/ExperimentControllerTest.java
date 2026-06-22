package com.halcyon.platform.experiment.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.experiment.dto.request.*;
import com.halcyon.platform.experiment.dto.response.ExperimentResponse;
import com.halcyon.platform.experiment.service.ExperimentLifecycleService;
import com.halcyon.platform.experiment.service.ExperimentService;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.security.UserPrincipal;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

@DisplayName("ExperimentController")
class ExperimentControllerTest {

    private ExperimentService experimentService;
    private ExperimentLifecycleService lifecycleService;
    private ExperimentController controller;

    private final UUID experimentId = UUID.randomUUID();
    private final UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "test@test.com", User.Role.EXPERIMENTER);
    private final ExperimentResponse dummyResponse = ExperimentResponse.builder()
            .id(UUID.randomUUID()).name("Test").status("DRAFT").build();

    @BeforeEach
    void setUp() {
        experimentService = mock(ExperimentService.class);
        lifecycleService = mock(ExperimentLifecycleService.class);
        controller = new ExperimentController(experimentService, lifecycleService);
    }

    @Test
    @DisplayName("create → 200")
    void create() {
        when(experimentService.create(any(), eq(principal))).thenReturn(dummyResponse);
        var request = new CreateExperimentRequest("btn_color", "Exp", null,
                new BigDecimal("0.5"), List.of(), 0, BigDecimal.ZERO, null, List.of(), List.of(), List.of());

        var result = controller.create(request, principal);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("getById → 200")
    void getById() {
        when(experimentService.getById(experimentId)).thenReturn(dummyResponse);
        var result = controller.getById(experimentId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("getAll → 200")
    void getAll() {
        when(experimentService.getAll(any(), any())).thenReturn(null);
        var pageRequest = new com.halcyon.platform.iam.dto.request.PageRequest();
        pageRequest.setPage(0);
        pageRequest.setSize(10);

        var result = controller.getAll(new ExperimentSearchRequest(null, null, null), pageRequest);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("update → 200")
    void update() {
        when(experimentService.update(eq(experimentId), any(), eq(principal))).thenReturn(dummyResponse);
        var result = controller.update(experimentId,
                new UpdateExperimentRequest(null, null, null, null, null, null, null, null, null, null), principal);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("delete → 204")
    void delete() {
        var result = controller.delete(experimentId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    @DisplayName("submitForReview → 200")
    void submitForReview() {
        when(lifecycleService.submitForReview(experimentId, principal)).thenReturn(dummyResponse);
        var result = controller.submitForReview(experimentId, principal);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("review → 200")
    void review() {
        when(lifecycleService.review(eq(experimentId), eq(principal), any())).thenReturn(dummyResponse);
        var result = controller.review(experimentId, new ReviewRequest("APPROVED", null), principal);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("start → 200")
    void start() {
        when(lifecycleService.start(experimentId)).thenReturn(dummyResponse);
        var result = controller.start(experimentId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("pause → 200")
    void pause() {
        when(lifecycleService.pause(experimentId)).thenReturn(dummyResponse);
        var result = controller.pause(experimentId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("resume → 200")
    void resume() {
        when(lifecycleService.resume(experimentId)).thenReturn(dummyResponse);
        var result = controller.resume(experimentId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("rollback → 200")
    void rollback() {
        when(lifecycleService.rollbackToControl(experimentId)).thenReturn(dummyResponse);
        var result = controller.rollback(experimentId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("complete → 200")
    void complete() {
        when(lifecycleService.complete(eq(experimentId), any())).thenReturn(dummyResponse);
        var result = controller.complete(experimentId,
                new CompleteExperimentRequest("ROLLOUT_WINNER", "comment", null));
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("archive → 200")
    void archive() {
        when(lifecycleService.archive(experimentId)).thenReturn(dummyResponse);
        var result = controller.archive(experimentId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("rework → 200")
    void rework() {
        when(lifecycleService.rework(experimentId)).thenReturn(dummyResponse);
        var result = controller.rework(experimentId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("getVersionHistory → 200")
    void getVersionHistory() {
        when(experimentService.getVersionHistory(experimentId)).thenReturn(List.of());
        var result = controller.getVersionHistory(experimentId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("getGuardrailTriggers → 200")
    void getGuardrailTriggers() {
        when(experimentService.getGuardrailTriggers(experimentId)).thenReturn(List.of());
        var result = controller.getGuardrailTriggers(experimentId);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
