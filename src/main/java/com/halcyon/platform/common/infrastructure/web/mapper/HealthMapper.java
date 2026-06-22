package com.halcyon.platform.common.infrastructure.web.mapper;

import com.halcyon.platform.common.infrastructure.web.dto.HealthResponse;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.mapstruct.Mapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.CompositeHealth;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthComponent;

@Mapper(config = MapperConfig.class)
public abstract class HealthMapper {

    @Value("${spring.application.name}")
    protected String appName;

    public HealthResponse toResponse(HealthComponent health) {
        if (health == null) {
            return null;
        }

        return HealthResponse.builder()
                .status(health.getStatus().getCode())
                .app(appName)
                .timestamp(Instant.now())
                .components(extractComponents(health))
                .build();
    }

    protected Map<String, HealthResponse.ComponentDetail> extractComponents(HealthComponent health) {
        if (health instanceof CompositeHealth compositeHealth) {
            Map<String, HealthResponse.ComponentDetail> components = new HashMap<>();
            compositeHealth.getComponents().forEach((name, component) -> components.put(name, toComponentDetail(component)));

            return components;
        }

        return null;
    }

    protected HealthResponse.ComponentDetail toComponentDetail(HealthComponent health) {
        return HealthResponse.ComponentDetail.builder()
                .status(health.getStatus().getCode())
                .details(extractDetails(health))
                .build();
    }

    protected Map<String, Object> extractDetails(HealthComponent healthComponent) {
        if (healthComponent instanceof Health health) {
            return health.getDetails();
        }

        return Collections.emptyMap();
    }
}
