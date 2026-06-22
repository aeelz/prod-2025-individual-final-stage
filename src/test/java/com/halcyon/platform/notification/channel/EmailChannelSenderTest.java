package com.halcyon.platform.notification.channel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.notification.enums.ChannelType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

@DisplayName("EmailChannelSender")
class EmailChannelSenderTest {

    private JavaMailSender mailSender;
    private EmailChannelSender sender;

    @BeforeEach
    void setUp() {
        mailSender = mock(JavaMailSender.class);
        sender = new EmailChannelSender(mailSender, new ObjectMapper());
    }

    @Test
    @DisplayName("getChannelType → EMAIL")
    void channelType() {
        assertThat(sender.getChannelType()).isEqualTo(ChannelType.EMAIL);
    }

    @Test
    @DisplayName("valid config → sends email to all recipients")
    void validConfig() {
        String config = "{\"to\":[\"a@example.com\",\"b@example.com\"]}";
        sender.send(config, "Alert Subject", "Alert body text");

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());

        SimpleMailMessage msg = captor.getValue();
        assertThat(msg.getSubject()).isEqualTo("Alert Subject");
        assertThat(msg.getText()).isEqualTo("Alert body text");
        assertThat(msg.getTo()).containsExactly("a@example.com", "b@example.com");
    }

    @Test
    @DisplayName("single recipient → sends correctly")
    void singleRecipient() {
        String config = "{\"to\":[\"team@example.com\"]}";
        sender.send(config, "Subject", "Body");

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        assertThat(captor.getValue().getTo()).containsExactly("team@example.com");
    }

    @Test
    @DisplayName("invalid config JSON → throws IllegalArgumentException")
    void invalidConfig() {
        assertThatThrownBy(() -> sender.send("not-json", "Subject", "Body"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid Email channel config");
    }

    @Test
    @DisplayName("mail sender throws → exception propagates")
    void senderThrows() {
        String config = "{\"to\":[\"a@example.com\"]}";
        doThrow(new RuntimeException("SMTP connection failed")).when(mailSender).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> sender.send(config, "Subject", "Body"))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("SMTP connection failed");
    }
}
