package com.halcyon.platform.common.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("OpenApiConfig")
class OpenApiConfigTest {

    @Test
    @DisplayName("creates OpenAPI bean with info and security scheme")
    void lottyOpenAPI() {
        OpenApiConfig config = new OpenApiConfig();
        OpenAPI openAPI = config.lottyOpenAPI();

        assertThat(openAPI.getInfo().getTitle()).isEqualTo("LOTTY A/B Platform API");
        assertThat(openAPI.getInfo().getVersion()).isEqualTo("1.0.0");
        assertThat(openAPI.getComponents().getSecuritySchemes()).containsKey("bearerAuth");
        assertThat(openAPI.getComponents().getSecuritySchemes().get("bearerAuth").getScheme()).isEqualTo("bearer");
    }
}
