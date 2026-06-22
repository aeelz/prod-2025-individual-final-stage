package com.halcyon.platform.notification.service;

import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.notification.domain.model.NotificationChannel;
import com.halcyon.platform.notification.domain.model.NotificationRule;
import com.halcyon.platform.notification.domain.repository.NotificationRuleRepository;
import com.halcyon.platform.notification.dto.request.CreateNotificationRuleRequest;
import com.halcyon.platform.notification.dto.request.UpdateNotificationRuleRequest;
import com.halcyon.platform.notification.dto.response.NotificationRuleResponse;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationRuleService {

    private final NotificationRuleRepository ruleRepository;
    private final NotificationChannelService channelService;

    @Transactional
    public NotificationRuleResponse create(CreateNotificationRuleRequest request) {
        NotificationChannel channel = channelService.findById(request.channelId());

        var rule = NotificationRule.builder()
                .name(request.name())
                .sourceType(request.sourceTypeAsEnum())
                .sourceId(request.sourceId())
                .eventType(request.eventTypeAsEnum())
                .severityFilter(request.severityFilter() != null
                        ? request.severityFilterAsEnum()
                        : null)
                .channel(channel)
                .messageTemplate(request.messageTemplate())
                .rateLimitCount(request.rateLimitCount())
                .rateLimitWindowSeconds(request.rateLimitWindowSeconds())
                .dedupWindowSeconds(request.dedupWindowSeconds())
                .isActive(true)
                .build();

        rule = ruleRepository.save(rule);
        log.info("Created notification rule: id={}, eventType={}", rule.getId(), request.eventType());
        return toResponse(rule);
    }

    @Transactional
    public NotificationRuleResponse update(UUID id, UpdateNotificationRuleRequest request) {
        NotificationRule rule = findById(id);

        if (request.name() != null) {
            rule.setName(request.name());
        }
        if (request.eventType() != null) {
            rule.setEventType(request.eventTypeAsEnum());
        }
        if (request.sourceType() != null) {
            rule.setSourceType(request.sourceTypeAsEnum());
        }
        if (request.sourceId() != null) {
            rule.setSourceId(request.sourceId());
        }
        if (request.severityFilter() != null) {
            rule.setSeverityFilter(request.severityFilterAsEnum());
        }
        if (request.channelId() != null) {
            rule.setChannel(channelService.findById(request.channelId()));
        }
        if (request.messageTemplate() != null) {
            rule.setMessageTemplate(request.messageTemplate());
        }
        if (request.rateLimitCount() != null) {
            rule.setRateLimitCount(request.rateLimitCount());
        }
        if (request.rateLimitWindowSeconds() != null) {
            rule.setRateLimitWindowSeconds(request.rateLimitWindowSeconds());
        }
        if (request.dedupWindowSeconds() != null) {
            rule.setDedupWindowSeconds(request.dedupWindowSeconds());
        }
        if (request.isActive() != null) {
            rule.setIsActive(request.isActive());
        }

        rule = ruleRepository.save(rule);
        return toResponse(rule);
    }

    @Transactional(readOnly = true)
    public NotificationRuleResponse getById(UUID id) {
        return toResponse(findById(id));
    }

    @Transactional(readOnly = true)
    public List<NotificationRuleResponse> getAll() {
        return ruleRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void delete(UUID id) {
        NotificationRule rule = findById(id);
        ruleRepository.delete(rule);
        log.info("Deleted notification rule: id={}", id);
    }

    private NotificationRule findById(UUID id) {
        return ruleRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(ErrorCode.NOTIFICATION_RULE_NOT_FOUND, id.toString()));
    }

    private NotificationRuleResponse toResponse(NotificationRule rule) {
        return NotificationRuleResponse.builder()
                .id(rule.getId())
                .name(rule.getName())
                .sourceType(rule.getSourceType().name())
                .sourceId(rule.getSourceId())
                .eventType(rule.getEventType().name())
                .severityFilter(rule.getSeverityFilter() != null
                        ? rule.getSeverityFilter().name()
                        : null)
                .channelId(rule.getChannel().getId())
                .channelName(rule.getChannel().getName())
                .messageTemplate(rule.getMessageTemplate())
                .rateLimitCount(rule.getRateLimitCount())
                .rateLimitWindowSeconds(rule.getRateLimitWindowSeconds())
                .dedupWindowSeconds(rule.getDedupWindowSeconds())
                .isActive(rule.getIsActive())
                .createdAt(rule.getCreatedAt())
                .updatedAt(rule.getUpdatedAt())
                .build();
    }
}
