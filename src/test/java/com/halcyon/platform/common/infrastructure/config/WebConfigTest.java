package com.halcyon.platform.common.infrastructure.config;

import static org.mockito.Mockito.*;

import com.halcyon.platform.iam.validation.InviteStatusConverter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.format.FormatterRegistry;

@DisplayName("WebConfig")
class WebConfigTest {

    @Test
    @DisplayName("registers InviteStatusConverter")
    void addFormatters() {
        InviteStatusConverter converter = mock(InviteStatusConverter.class);
        WebConfig config = new WebConfig(converter);
        FormatterRegistry registry = mock(FormatterRegistry.class);

        config.addFormatters(registry);

        verify(registry).addConverter(converter);
    }
}
