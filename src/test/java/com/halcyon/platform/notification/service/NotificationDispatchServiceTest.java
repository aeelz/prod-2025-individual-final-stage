package com.halcyon.platform.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.halcyon.platform.notification.channel.ChannelSenderRegistry;
import com.halcyon.platform.notification.channel.NotificationChannelSender;
import com.halcyon.platform.notification.domain.model.NotificationChannel;
import com.halcyon.platform.notification.domain.model.NotificationLog;
import com.halcyon.platform.notification.domain.model.NotificationRule;
import com.halcyon.platform.notification.domain.repository.NotificationLogRepository;
import com.halcyon.platform.notification.domain.repository.NotificationRuleRepository;
import com.halcyon.platform.notification.enums.*;
import com.halcyon.platform.notification.event.PlatformNotificationEvent;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@DisplayName("NotificationDispatchService")
class NotificationDispatchServiceTest {

    private NotificationRuleRepository ruleRepository;
    private NotificationLogRepository logRepository;
    private NotificationMessageRenderer messageRenderer;
    private ChannelSenderRegistry channelSenderRegistry;
    private NotificationChannelSender mockSender;
    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private NotificationDispatchService service;

    @BeforeEach
    void setUp() {
        ruleRepository = mock(NotificationRuleRepository.class);
        logRepository = mock(NotificationLogRepository.class);
        messageRenderer = new NotificationMessageRenderer();
        channelSenderRegistry = mock(ChannelSenderRegistry.class);
        mockSender = mock(NotificationChannelSender.class);
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        when(valueOps.setIfAbsent(any(), any(), any())).thenReturn(true);
        service = new NotificationDispatchService(ruleRepository, logRepository, messageRenderer, channelSenderRegistry,
                redisTemplate);
    }

    private PlatformNotificationEvent buildEvent(NotificationEventType type, NotificationSeverity severity) {
        return PlatformNotificationEvent.builder()
                .eventType(type)
                .severity(severity)
                .sourceType(SourceType.EXPERIMENT)
                .sourceId(UUID.randomUUID())
                .ownerId(UUID.randomUUID())
                .experimentId(UUID.randomUUID())
                .experimentName("Test Experiment")
                .flagKey("test_flag")
                .build();
    }

    private NotificationRule buildRule(NotificationChannel channel) {
        return NotificationRule.builder()
                .id(UUID.randomUUID())
                .name("Test Rule")
                .sourceType(SourceType.ALL)
                .eventType(NotificationEventType.EXPERIMENT_STARTED)
                .channel(channel)
                .isActive(true)
                .build();
    }

    private NotificationChannel buildChannel() {
        return NotificationChannel.builder()
                .id(UUID.randomUUID())
                .name("Test Channel")
                .channelType(ChannelType.SLACK)
                .isActive(true)
                .build();
    }

    @Nested
    @DisplayName("dispatch")
    class Dispatch {

        @Test
        @DisplayName("no matching rules → no notifications sent")
        void noMatchingRules() {
            when(ruleRepository.findMatchingRules(any(), any(), any(), any()))
                    .thenReturn(List.of());

            var event = buildEvent(NotificationEventType.EXPERIMENT_STARTED, NotificationSeverity.INFO);
            service.dispatch(event);

            verify(logRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("matching rule → notification sent and logged")
        void matchingRuleSendsNotification() {
            NotificationChannel channel = buildChannel();
            NotificationRule rule = buildRule(channel);

            when(ruleRepository.findMatchingRules(any(), any(), any(), any()))
                    .thenReturn(List.of(rule));
            when(channelSenderRegistry.getSender(ChannelType.SLACK)).thenReturn(mockSender);

            var event = buildEvent(NotificationEventType.EXPERIMENT_STARTED, NotificationSeverity.INFO);
            service.dispatch(event);

            verify(mockSender).send(any(), any(), any());

            ArgumentCaptor<NotificationLog> logCaptor = ArgumentCaptor.forClass(NotificationLog.class);
            verify(logRepository).saveAndFlush(logCaptor.capture());
            assertThat(logCaptor.getValue().getStatus()).isEqualTo(NotificationStatus.SENT);
        }

        @Test
        @DisplayName("dedup within window → DEDUPLICATED status")
        void deduplicated() {
            NotificationChannel channel = buildChannel();
            NotificationRule rule = buildRule(channel);
            rule.setDedupWindowSeconds(300);

            when(ruleRepository.findMatchingRules(any(), any(), any(), any()))
                    .thenReturn(List.of(rule));

            when(valueOps.setIfAbsent(any(), any(), any())).thenReturn(false);

            var event = buildEvent(NotificationEventType.EXPERIMENT_STARTED, NotificationSeverity.INFO);
            service.dispatch(event);

            verify(mockSender, never()).send(any(), any(), any());

            ArgumentCaptor<NotificationLog> logCaptor = ArgumentCaptor.forClass(NotificationLog.class);
            verify(logRepository).saveAndFlush(logCaptor.capture());
            assertThat(logCaptor.getValue().getStatus()).isEqualTo(NotificationStatus.DEDUPLICATED);
        }

        @Test
        @DisplayName("rate limit exceeded → RATE_LIMITED status")
        void rateLimited() {
            NotificationChannel channel = buildChannel();
            NotificationRule rule = buildRule(channel);
            rule.setRateLimitCount(5);
            rule.setRateLimitWindowSeconds(3600);

            when(ruleRepository.findMatchingRules(any(), any(), any(), any()))
                    .thenReturn(List.of(rule));

            when(valueOps.setIfAbsent(any(), any(), any())).thenReturn(true);
            when(logRepository.countSentByRuleIdSince(eq(rule.getId()), any()))
                    .thenReturn(5L);

            var event = buildEvent(NotificationEventType.EXPERIMENT_STARTED, NotificationSeverity.INFO);
            service.dispatch(event);

            verify(mockSender, never()).send(any(), any(), any());

            ArgumentCaptor<NotificationLog> logCaptor = ArgumentCaptor.forClass(NotificationLog.class);
            verify(logRepository).saveAndFlush(logCaptor.capture());
            assertThat(logCaptor.getValue().getStatus()).isEqualTo(NotificationStatus.RATE_LIMITED);
        }

        @Test
        @DisplayName("sender throws → FAILED status with error")
        void senderFailure() {
            NotificationChannel channel = buildChannel();
            NotificationRule rule = buildRule(channel);

            when(ruleRepository.findMatchingRules(any(), any(), any(), any()))
                    .thenReturn(List.of(rule));
            when(channelSenderRegistry.getSender(ChannelType.SLACK)).thenReturn(mockSender);
            doThrow(new RuntimeException("connection refused")).when(mockSender).send(any(), any(), any());

            var event = buildEvent(NotificationEventType.EXPERIMENT_STARTED, NotificationSeverity.INFO);
            service.dispatch(event);

            ArgumentCaptor<NotificationLog> logCaptor = ArgumentCaptor.forClass(NotificationLog.class);
            verify(logRepository).saveAndFlush(logCaptor.capture());
            assertThat(logCaptor.getValue().getStatus()).isEqualTo(NotificationStatus.FAILED);
            assertThat(logCaptor.getValue().getErrorMessage()).contains("connection refused");
        }

        @Test
        @DisplayName("severity filter → low-severity event skipped")
        void severityFilter() {
            NotificationChannel channel = buildChannel();
            NotificationRule rule = buildRule(channel);
            rule.setSeverityFilter(NotificationSeverity.CRITICAL);

            when(ruleRepository.findMatchingRules(any(), any(), any(), any()))
                    .thenReturn(List.of(rule));

            var event = buildEvent(NotificationEventType.EXPERIMENT_STARTED, NotificationSeverity.INFO);
            service.dispatch(event);

            verify(mockSender, never()).send(any(), any(), any());
            verify(logRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("guardrail event → includes metadata in body")
        void guardrailMetadata() {
            NotificationChannel channel = buildChannel();
            NotificationRule rule = NotificationRule.builder()
                    .id(UUID.randomUUID())
                    .name("Guardrail Rule")
                    .sourceType(SourceType.ALL)
                    .eventType(NotificationEventType.GUARDRAIL_TRIGGERED)
                    .channel(channel)
                    .isActive(true)
                    .build();

            when(ruleRepository.findMatchingRules(any(), any(), any(), any()))
                    .thenReturn(List.of(rule));
            when(channelSenderRegistry.getSender(ChannelType.SLACK)).thenReturn(mockSender);

            var event = PlatformNotificationEvent.builder()
                    .eventType(NotificationEventType.GUARDRAIL_TRIGGERED)
                    .severity(NotificationSeverity.CRITICAL)
                    .sourceType(SourceType.EXPERIMENT)
                    .sourceId(UUID.randomUUID())
                    .ownerId(UUID.randomUUID())
                    .experimentId(UUID.randomUUID())
                    .experimentName("AB Test")
                    .flagKey("flag_key")
                    .metadata(Map.of("metricKey", "error_rate", "threshold", "0.05", "actualValue", "0.12"))
                    .build();

            service.dispatch(event);

            ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
            verify(mockSender).send(any(), any(), bodyCaptor.capture());
            assertThat(bodyCaptor.getValue()).contains("error_rate");
            assertThat(bodyCaptor.getValue()).contains("0.05");
            assertThat(bodyCaptor.getValue()).contains("0.12");
        }
    }
}
