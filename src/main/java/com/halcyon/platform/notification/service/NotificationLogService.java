package com.halcyon.platform.notification.service;

import com.halcyon.platform.notification.domain.model.NotificationLog;
import com.halcyon.platform.notification.domain.repository.NotificationLogRepository;
import com.halcyon.platform.notification.dto.response.NotificationLogListResponse;
import com.halcyon.platform.notification.dto.response.NotificationLogResponse;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationLogService {

    private final NotificationLogRepository logRepository;

    @Transactional(readOnly = true)
    public NotificationLogListResponse getHistory(Pageable pageable) {
        Page<NotificationLogResponse> page = logRepository.findAllByOrderByCreatedAtDesc(pageable)
                .map(this::toResponse);
        return NotificationLogListResponse.of(page);
    }

    @Transactional(readOnly = true)
    public NotificationLogListResponse getByExperimentId(UUID experimentId, Pageable pageable) {
        Page<NotificationLogResponse> page = logRepository
                .findByExperimentIdOrderByCreatedAtDesc(experimentId, pageable)
                .map(this::toResponse);
        return NotificationLogListResponse.of(page);
    }

    private NotificationLogResponse toResponse(NotificationLog entry) {
        return NotificationLogResponse.builder()
                .id(entry.getId())
                .ruleId(entry.getRuleId())
                .channelId(entry.getChannelId())
                .eventType(entry.getEventType().name())
                .severity(entry.getSeverity().name())
                .subject(entry.getSubject())
                .body(entry.getBody())
                .fingerprint(entry.getFingerprint())
                .sourceType(entry.getSourceType() != null
                        ? entry.getSourceType().name()
                        : null)
                .sourceId(entry.getSourceId())
                .experimentId(entry.getExperimentId())
                .status(entry.getStatus().name())
                .errorMessage(entry.getErrorMessage())
                .createdAt(entry.getCreatedAt())
                .build();
    }
}
