package com.halcyon.platform.notification.channel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.notification.enums.ChannelType;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;

@DisplayName("ChannelSenderRegistry")
class ChannelSenderRegistryTest {

    private static final RestClient REST_CLIENT = mock(RestClient.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final JavaMailSender MAIL_SENDER = mock(JavaMailSender.class);

    @Test
    @DisplayName("lookup by type → returns correct sender")
    void lookupByType() {
        var slack = new SlackChannelSender(REST_CLIENT, OBJECT_MAPPER);
        var telegram = new TelegramChannelSender(REST_CLIENT, OBJECT_MAPPER);
        var email = new EmailChannelSender(MAIL_SENDER, OBJECT_MAPPER);
        var registry = new ChannelSenderRegistry(List.of(slack, telegram, email));

        assertThat(registry.getSender(ChannelType.SLACK)).isSameAs(slack);
        assertThat(registry.getSender(ChannelType.TELEGRAM)).isSameAs(telegram);
        assertThat(registry.getSender(ChannelType.EMAIL)).isSameAs(email);
    }

    @Test
    @DisplayName("missing type → throws IllegalArgumentException")
    void missingType() {
        var registry = new ChannelSenderRegistry(
                List.of(new SlackChannelSender(REST_CLIENT, OBJECT_MAPPER)));

        assertThatThrownBy(() -> registry.getSender(ChannelType.TELEGRAM))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("TELEGRAM");
    }
}
