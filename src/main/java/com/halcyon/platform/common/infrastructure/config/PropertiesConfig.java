package com.halcyon.platform.common.infrastructure.config;

import com.halcyon.platform.iam.config.AdminProperties;
import com.halcyon.platform.iam.config.InviteProperties;
import com.halcyon.platform.iam.config.JwtProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({ JwtProperties.class, AdminProperties.class, InviteProperties.class })
public class PropertiesConfig {}
