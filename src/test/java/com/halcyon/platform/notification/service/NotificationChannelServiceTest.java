package com.halcyon.platform.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.notification.domain.model.NotificationChannel;
import com.halcyon.platform.notification.domain.repository.NotificationChannelRepository;
import com.halcyon.platform.notification.dto.request.CreateNotificationChannelRequest;
import com.halcyon.platform.notification.dto.request.UpdateNotificationChannelRequest;
import com.halcyon.platform.notification.dto.response.NotificationChannelResponse;
import com.halcyon.platform.notification.enums.ChannelType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("NotificationChannelService")
class NotificationChannelServiceTest {

    private NotificationChannelRepository channelRepository;
    private NotificationChannelService service;

    @BeforeEach
    void setUp() {
        channelRepository = mock(NotificationChannelRepository.class);
        service = new NotificationChannelService(channelRepository);
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("SLACK channel → created")
        void successSlack() {
            when(channelRepository.save(any())).thenAnswer(inv -> {
                NotificationChannel c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });

            var request = new CreateNotificationChannelRequest("Slack", "SLACK", "{\"webhook\":\"url\"}");
            NotificationChannelResponse response = service.create(request);

            assertThat(response).isNotNull();
            assertThat(response.getName()).isEqualTo("Slack");
            assertThat(response.getChannelType()).isEqualTo("SLACK");
            verify(channelRepository).save(any(NotificationChannel.class));
        }

        @Test
        @DisplayName("TELEGRAM channel → created")
        void successTelegram() {
            when(channelRepository.save(any())).thenAnswer(inv -> {
                NotificationChannel c = inv.getArgument(0);
                c.setId(UUID.randomUUID());
                return c;
            });

            var request = new CreateNotificationChannelRequest("Telegram", "TELEGRAM", null);
            NotificationChannelResponse response = service.create(request);

            assertThat(response.getChannelType()).isEqualTo("TELEGRAM");
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        @DisplayName("valid update → fields changed")
        void success() {
            NotificationChannel channel = NotificationChannel.builder()
                    .id(UUID.randomUUID())
                    .name("Old Name")
                    .channelType(ChannelType.SLACK)
                    .isActive(true)
                    .build();

            when(channelRepository.findById(channel.getId())).thenReturn(Optional.of(channel));
            when(channelRepository.save(any())).thenReturn(channel);

            var request = new UpdateNotificationChannelRequest("New Name", null, null, false);
            NotificationChannelResponse response = service.update(channel.getId(), request);

            assertThat(response.getName()).isEqualTo("New Name");
            assertThat(response.getIsActive()).isFalse();
        }

        @Test
        @DisplayName("not found → NOTIFICATION_CHANNEL_NOT_FOUND")
        void notFound() {
            UUID id = UUID.randomUUID();
            when(channelRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update(id,
                    new UpdateNotificationChannelRequest("n", null, null, null)))
                            .isInstanceOf(NotFoundException.class)
                            .extracting("errorCode").isEqualTo(ErrorCode.NOTIFICATION_CHANNEL_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("getById")
    class GetById {

        @Test
        @DisplayName("found → returns response")
        void found() {
            NotificationChannel channel = NotificationChannel.builder()
                    .id(UUID.randomUUID())
                    .name("Test")
                    .channelType(ChannelType.EMAIL)
                    .isActive(true)
                    .build();

            when(channelRepository.findById(channel.getId())).thenReturn(Optional.of(channel));

            NotificationChannelResponse response = service.getById(channel.getId());

            assertThat(response.getName()).isEqualTo("Test");
        }

        @Test
        @DisplayName("not found → NOTIFICATION_CHANNEL_NOT_FOUND")
        void notFound() {
            UUID id = UUID.randomUUID();
            when(channelRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getById(id))
                    .isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    @DisplayName("getAll")
    class GetAll {

        @Test
        @DisplayName("returns all channels")
        void returnsAll() {
            var ch1 = NotificationChannel.builder()
                    .id(UUID.randomUUID()).name("A").channelType(ChannelType.SLACK).isActive(true).build();
            var ch2 = NotificationChannel.builder()
                    .id(UUID.randomUUID()).name("B").channelType(ChannelType.EMAIL).isActive(true).build();

            when(channelRepository.findAll()).thenReturn(List.of(ch1, ch2));

            List<NotificationChannelResponse> result = service.getAll();

            assertThat(result).hasSize(2);
        }
    }
}
