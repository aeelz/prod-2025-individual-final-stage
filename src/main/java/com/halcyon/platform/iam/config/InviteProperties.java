package com.halcyon.platform.iam.config;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.invite")
public class InviteProperties {

    private Duration ttl = Duration.ofHours(48);
    private Duration expiryCheckInterval = Duration.ofMinutes(10);
}
