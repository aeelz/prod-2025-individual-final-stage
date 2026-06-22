package com.halcyon.platform.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.notification.domain.model.NotificationChannel;
import com.halcyon.platform.notification.domain.model.NotificationRule;
import com.halcyon.platform.notification.domain.repository.NotificationRuleRepository;
import com.halcyon.platform.notification.dto.request.CreateNotificationRuleRequest;
import com.halcyon.platform.notification.dto.request.UpdateNotificationRuleRequest;
import com.halcyon.platform.notification.dto.response.NotificationRuleResponse;
import com.halcyon.platform.notification.enums.ChannelType;
import com.halcyon.platform.notification.enums.NotificationEventType;
import com.halcyon.platform.notification.enums.SourceType;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("NotificationRuleService")
class NotificationRuleServiceTest {

    private NotificationRuleRepository ruleRepository;
    private NotificationChannelService channelService;
    private NotificationRuleService service;

    @BeforeEach
    void setUp() {
        ruleRepository = mock(NotificationRuleRepository.class);
        channelService = mock(NotificationChannelService.class);
        service = new NotificationRuleService(ruleRepository, channelService);
    }

    private NotificationChannel buildChannel() {
        return NotificationChannel.builder()
                .id(UUID.randomUUID())
                .name("Slack Channel")
                .channelType(ChannelType.SLACK)
                .isActive(true)
                .build();
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("valid request → rule created")
        void success() {
            NotificationChannel channel = buildChannel();
            when(channelService.findById(channel.getId())).thenReturn(channel);
            when(ruleRepository.save(any())).thenAnswer(inv -> {
                NotificationRule r = inv.getArgument(0);
                r.setId(UUID.randomUUID());
                return r;
            });

            var request = new CreateNotificationRuleRequest(
                    "Alert", "ALL", null, "EXPERIMENT_STARTED", null,
                    channel.getId(), null, null, null, null);

            NotificationRuleResponse response = service.create(request);

            assertThat(response).isNotNull();
            assertThat(response.getName()).isEqualTo("Alert");
            assertThat(response.getEventType()).isEqualTo("EXPERIMENT_STARTED");
            assertThat(response.getSeverityFilter()).isNull();
            verify(ruleRepository).save(any(NotificationRule.class));
        }

        @Test
        @DisplayName("with severityFilter → filter stored")
        void withSeverityFilter() {
            NotificationChannel channel = buildChannel();
            when(channelService.findById(channel.getId())).thenReturn(channel);
            when(ruleRepository.save(any())).thenAnswer(inv -> {
                NotificationRule r = inv.getArgument(0);
                r.setId(UUID.randomUUID());
                return r;
            });

            var request = new CreateNotificationRuleRequest(
                    "Alert", "ALL", null, "EXPERIMENT_STARTED", "WARNING",
                    channel.getId(), null, null, null, null);

            NotificationRuleResponse response = service.create(request);

            assertThat(response.getSeverityFilter()).isEqualTo("WARNING");
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        @DisplayName("valid update → fields changed")
        void success() {
            NotificationChannel channel = buildChannel();
            NotificationRule rule = NotificationRule.builder()
                    .id(UUID.randomUUID())
                    .name("Old Name")
                    .sourceType(SourceType.ALL)
                    .eventType(NotificationEventType.EXPERIMENT_STARTED)
                    .channel(channel)
                    .isActive(true)
                    .build();

            when(ruleRepository.findById(rule.getId())).thenReturn(Optional.of(rule));
            when(ruleRepository.save(any())).thenReturn(rule);

            var request = new UpdateNotificationRuleRequest(
                    "New Name", null, null, null, null, null, null, null, null, null, null);

            NotificationRuleResponse response = service.update(rule.getId(), request);

            assertThat(response.getName()).isEqualTo("New Name");
        }

        @Test
        @DisplayName("not found → NOTIFICATION_RULE_NOT_FOUND")
        void notFound() {
            UUID id = UUID.randomUUID();
            when(ruleRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update(id,
                    new UpdateNotificationRuleRequest("n", null, null, null, null, null, null, null, null, null, null)))
                            .isInstanceOf(NotFoundException.class)
                            .extracting("errorCode").isEqualTo(ErrorCode.NOTIFICATION_RULE_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        @DisplayName("existing rule → deleted")
        void success() {
            NotificationChannel channel = buildChannel();
            NotificationRule rule = NotificationRule.builder()
                    .id(UUID.randomUUID())
                    .name("Rule")
                    .sourceType(SourceType.ALL)
                    .eventType(NotificationEventType.EXPERIMENT_STARTED)
                    .channel(channel)
                    .isActive(true)
                    .build();

            when(ruleRepository.findById(rule.getId())).thenReturn(Optional.of(rule));

            service.delete(rule.getId());

            verify(ruleRepository).delete(rule);
        }

        @Test
        @DisplayName("not found → NOTIFICATION_RULE_NOT_FOUND")
        void notFound() {
            UUID id = UUID.randomUUID();
            when(ruleRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.delete(id))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.NOTIFICATION_RULE_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("getById")
    class GetById {

        @Test
        @DisplayName("found → returns response")
        void found() {
            NotificationChannel channel = buildChannel();
            NotificationRule rule = NotificationRule.builder()
                    .id(UUID.randomUUID())
                    .name("Rule")
                    .sourceType(SourceType.ALL)
                    .eventType(NotificationEventType.EXPERIMENT_STARTED)
                    .channel(channel)
                    .isActive(true)
                    .build();

            when(ruleRepository.findById(rule.getId())).thenReturn(Optional.of(rule));

            NotificationRuleResponse response = service.getById(rule.getId());

            assertThat(response.getName()).isEqualTo("Rule");
        }

        @Test
        @DisplayName("not found → NOTIFICATION_RULE_NOT_FOUND")
        void notFound() {
            UUID id = UUID.randomUUID();
            when(ruleRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getById(id))
                    .isInstanceOf(NotFoundException.class);
        }
    }
}
