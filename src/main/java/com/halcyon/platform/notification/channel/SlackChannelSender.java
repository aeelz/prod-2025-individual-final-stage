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
public class SlackChannelSender implements NotificationChannelSender {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    @Override
    public ChannelType getChannelType() {
        return ChannelType.SLACK;
    }

    @Override
    public void send(String configJson, String subject, String body) {
        SlackConfig cfg = parseConfig(configJson);
        String text = "*" + subject + "*\n" + body;

        restClient.post()
                .uri(cfg.webhookUrl())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("text", text))
                .retrieve()
                .toBodilessEntity();

        log.info("[SLACK] Notification sent to webhook={}", maskUrl(cfg.webhookUrl()));
    }

    private SlackConfig parseConfig(String configJson) {
        try {
            return objectMapper.readValue(configJson, SlackConfig.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid Slack channel config: " + e.getMessage(), e);
        }
    }

    private String maskUrl(String url) {
        if (url == null || url.length() < 20) {
            return "***";
        }
        return url.substring(0, 20) + "***";
    }

    record SlackConfig(String webhookUrl) {}
}
