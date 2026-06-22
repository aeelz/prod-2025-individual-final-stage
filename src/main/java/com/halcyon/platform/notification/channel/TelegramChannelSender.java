package com.halcyon.platform.notification.channel;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.notification.enums.ChannelType;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@RequiredArgsConstructor
@Slf4j
public class TelegramChannelSender implements NotificationChannelSender {

    private static final String API_URL = "https://api.telegram.org/bot%s/sendMessage";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    @Override
    public ChannelType getChannelType() {
        return ChannelType.TELEGRAM;
    }

    @Override
    public void send(String configJson, String subject, String body) {
        TelegramConfig cfg = parseConfig(configJson);
        String text = subject + "\n\n" + body;

        restClient.post()
                .uri(API_URL.formatted(cfg.botToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("chat_id", cfg.chatId(), "text", text))
                .retrieve()
                .toBodilessEntity();

        log.info("[TELEGRAM] Notification sent to chatId={}", cfg.chatId());
    }

    private TelegramConfig parseConfig(String configJson) {
        try {
            return objectMapper.readValue(configJson, TelegramConfig.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid Telegram channel config: " + e.getMessage(), e);
        }
    }

    record TelegramConfig(String botToken, String chatId) {}
}
