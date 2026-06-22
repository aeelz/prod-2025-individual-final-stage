package com.halcyon.platform.notification.channel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.notification.enums.ChannelType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

@DisplayName("SlackChannelSender")
class SlackChannelSenderTest {

    private SlackChannelSender sender;

    @BeforeEach
    void setUp() {
        RestClient restClient = mock(RestClient.class, RETURNS_DEEP_STUBS);
        sender = new SlackChannelSender(restClient, new ObjectMapper());
    }

    @Test
    @DisplayName("getChannelType → SLACK")
    void channelType() {
        assertThat(sender.getChannelType()).isEqualTo(ChannelType.SLACK);
    }

    @Test
    @DisplayName("valid config → calls webhook URL without exception")
    void validConfig() {
        String config = "{\"webhookUrl\":\"https://hooks.slack.com/services/T.../B.../xxx\"}";
        sender.send(config, "Subject", "Body text");
    }

    @Test
    @DisplayName("invalid config JSON → throws IllegalArgumentException")
    void invalidConfig() {
        assertThatThrownBy(() -> sender.send("not-json", "Subject", "Body"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid Slack channel config");
    }
}
