package com.halcyon.platform.notification.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class NotificationConfig {

    @Bean
    public RestClient notificationRestClient() {
        return RestClient.create();
    }
}
