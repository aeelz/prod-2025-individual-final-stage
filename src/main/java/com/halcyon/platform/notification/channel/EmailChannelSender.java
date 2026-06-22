package com.halcyon.platform.notification.channel;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.notification.enums.ChannelType;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class EmailChannelSender implements NotificationChannelSender {

    private final JavaMailSender mailSender;
    private final ObjectMapper objectMapper;

    @Override
    public ChannelType getChannelType() {
        return ChannelType.EMAIL;
    }

    @Override
    public void send(String configJson, String subject, String body) {
        EmailConfig cfg = parseConfig(configJson);

        var message = new SimpleMailMessage();
        message.setTo(cfg.to().toArray(String[]::new));
        message.setSubject(subject);
        message.setText(body);

        mailSender.send(message);

        log.info("[EMAIL] Notification sent to {} recipients", cfg.to().size());
    }

    private EmailConfig parseConfig(String configJson) {
        try {
            return objectMapper.readValue(configJson, EmailConfig.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid Email channel config: " + e.getMessage(), e);
        }
    }

    record EmailConfig(List<String> to) {}
}
