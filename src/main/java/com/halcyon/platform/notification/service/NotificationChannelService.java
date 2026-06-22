package com.halcyon.platform.notification.service;

import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.notification.domain.model.NotificationChannel;
import com.halcyon.platform.notification.domain.repository.NotificationChannelRepository;
import com.halcyon.platform.notification.dto.request.CreateNotificationChannelRequest;
import com.halcyon.platform.notification.dto.request.UpdateNotificationChannelRequest;
import com.halcyon.platform.notification.dto.response.NotificationChannelResponse;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationChannelService {

    private final NotificationChannelRepository channelRepository;

    @Transactional
    public NotificationChannelResponse create(CreateNotificationChannelRequest request) {
        var channel = NotificationChannel.builder()
                .name(request.name())
                .channelType(request.channelTypeAsEnum())
                .config(request.config())
                .isActive(true)
                .build();

        channel = channelRepository.save(channel);
        log.info("Created notification channel: id={}, type={}", channel.getId(), request.channelType());
        return toResponse(channel);
    }

    @Transactional
    public NotificationChannelResponse update(UUID id, UpdateNotificationChannelRequest request) {
        NotificationChannel channel = findById(id);

        if (request.name() != null) {
            channel.setName(request.name());
        }
        if (request.channelType() != null) {
            channel.setChannelType(request.channelTypeAsEnum());
        }
        if (request.config() != null) {
            channel.setConfig(request.config());
        }
        if (request.isActive() != null) {
            channel.setIsActive(request.isActive());
        }

        channel = channelRepository.save(channel);
        return toResponse(channel);
    }

    @Transactional(readOnly = true)
    public NotificationChannelResponse getById(UUID id) {
        return toResponse(findById(id));
    }

    @Transactional(readOnly = true)
    public List<NotificationChannelResponse> getAll() {
        return channelRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    public NotificationChannel findById(UUID id) {
        return channelRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(ErrorCode.NOTIFICATION_CHANNEL_NOT_FOUND, id.toString()));
    }

    private NotificationChannelResponse toResponse(NotificationChannel channel) {
        return NotificationChannelResponse.builder()
                .id(channel.getId())
                .name(channel.getName())
                .channelType(channel.getChannelType().name())
                .config(channel.getConfig())
                .isActive(channel.getIsActive())
                .createdAt(channel.getCreatedAt())
                .updatedAt(channel.getUpdatedAt())
                .build();
    }
}
