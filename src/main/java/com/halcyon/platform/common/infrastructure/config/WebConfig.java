package com.halcyon.platform.common.infrastructure.config;

import com.halcyon.platform.iam.validation.InviteStatusConverter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final InviteStatusConverter inviteStatusConverter;

    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(inviteStatusConverter);
    }
}
