package com.halcyon.platform.flag.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.flag.dto.request.CreateFeatureFlagRequest;
import com.halcyon.platform.flag.dto.request.UpdateFeatureFlagRequest;
import com.halcyon.platform.flag.dto.response.FeatureFlagResponse;
import com.halcyon.platform.flag.service.FeatureFlagService;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.security.UserPrincipal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

@DisplayName("FeatureFlagController")
class FeatureFlagControllerTest {

    private FeatureFlagService service;
    private FeatureFlagController controller;
    private final UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "test@test.com", User.Role.EXPERIMENTER);

    @BeforeEach
    void setUp() {
        service = mock(FeatureFlagService.class);
        controller = new FeatureFlagController(service);
    }

    @Test
    @DisplayName("create → 201")
    void create() {
        var request = new CreateFeatureFlagRequest("btn", "STRING", "green", null);
        var response = FeatureFlagResponse.builder().flagKey("btn").build();
        when(service.create(eq(request), eq(principal))).thenReturn(response);

        var result = controller.create(request, principal);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(result.getBody().getFlagKey()).isEqualTo("btn");
    }

    @Test
    @DisplayName("getByKey → 200")
    void getByKey() {
        var response = FeatureFlagResponse.builder().flagKey("btn").build();
        when(service.getByKey("btn")).thenReturn(response);

        var result = controller.getByKey("btn");

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("getAll → 200")
    void getAll() {
        when(service.getAll(any(), any())).thenReturn(null);
        var pageRequest = new com.halcyon.platform.iam.dto.request.PageRequest();
        pageRequest.setPage(0);
        pageRequest.setSize(10);

        var result = controller.getAll(null, pageRequest);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("update → 200")
    void update() {
        var response = FeatureFlagResponse.builder().flagKey("btn").defaultValue("red").build();
        when(service.updateDefaultValue(eq("btn"), any())).thenReturn(response);

        var result = controller.update("btn", new UpdateFeatureFlagRequest("red"));

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
