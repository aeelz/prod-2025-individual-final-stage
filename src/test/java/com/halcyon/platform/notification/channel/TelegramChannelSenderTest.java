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

@DisplayName("TelegramChannelSender")
class TelegramChannelSenderTest {

    private TelegramChannelSender sender;

    @BeforeEach
    void setUp() {
        RestClient restClient = mock(RestClient.class, RETURNS_DEEP_STUBS);
        sender = new TelegramChannelSender(restClient, new ObjectMapper());
    }

    @Test
    @DisplayName("getChannelType → TELEGRAM")
    void channelType() {
        assertThat(sender.getChannelType()).isEqualTo(ChannelType.TELEGRAM);
    }

    @Test
    @DisplayName("valid config → calls REST API without exception")
    void validConfig() {
        String config = "{\"botToken\":\"123:ABC\",\"chatId\":\"-100123\"}";
        sender.send(config, "Subject", "Body text");
    }

    @Test
    @DisplayName("invalid config JSON → throws IllegalArgumentException")
    void invalidConfig() {
        assertThatThrownBy(() -> sender.send("{invalid}", "Subject", "Body"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid Telegram channel config");
    }
}
