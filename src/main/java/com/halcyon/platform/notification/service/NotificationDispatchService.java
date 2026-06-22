package com.halcyon.platform.notification.service;

import com.halcyon.platform.notification.channel.ChannelSenderRegistry;
import com.halcyon.platform.notification.domain.model.NotificationLog;
import com.halcyon.platform.notification.domain.model.NotificationRule;
import com.halcyon.platform.notification.domain.repository.NotificationLogRepository;
import com.halcyon.platform.notification.domain.repository.NotificationRuleRepository;
import com.halcyon.platform.notification.enums.NotificationStatus;
import com.halcyon.platform.notification.event.PlatformNotificationEvent;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationDispatchService {

    private final NotificationRuleRepository ruleRepository;
    private final NotificationLogRepository logRepository;
    private final NotificationMessageRenderer messageRenderer;
    private final ChannelSenderRegistry channelSenderRegistry;
    private final StringRedisTemplate redisTemplate;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void dispatch(PlatformNotificationEvent event) {
        List<NotificationRule> rules = ruleRepository.findMatchingRules(
                event.getEventType(),
                event.getSourceType(),
                event.getSourceId(),
                event.getOwnerId());

        if (rules.isEmpty()) {
            log.debug("No matching notification rules for event type={}", event.getEventType());
            return;
        }

        for (NotificationRule rule : rules) {
            processRule(rule, event);
        }
    }

    private void processRule(NotificationRule rule, PlatformNotificationEvent event) {
        if (isSeverityBlocked(rule, event)) {
            return;
        }

        String subject = messageRenderer.renderSubject(rule.getMessageTemplate(), event);
        String body = messageRenderer.renderBody(rule.getMessageTemplate(), event);
        String fingerprint = buildFingerprint(rule.getId(), event);

        if (isDuplicated(rule, fingerprint)) {
            saveLog(rule, event, subject, body, fingerprint, NotificationStatus.DEDUPLICATED, null);
            return;
        }

        if (isRateLimited(rule)) {
            saveLog(rule, event, subject, body, fingerprint, NotificationStatus.RATE_LIMITED, null);
            return;
        }

        sendAndLog(rule, event, subject, body, fingerprint);
    }

    private boolean isSeverityBlocked(NotificationRule rule, PlatformNotificationEvent event) {
        if (rule.getSeverityFilter() == null) {
            return false;
        }
        boolean blocked = event.getSeverity().ordinal() < rule.getSeverityFilter().ordinal();
        if (blocked) {
            log.debug("Notification skipped by severity filter: rule={}, eventSeverity={}, filter={}",
                    rule.getId(), event.getSeverity(), rule.getSeverityFilter());
        }
        return blocked;
    }

    private boolean isDuplicated(NotificationRule rule, String fingerprint) {
        if (rule.getDedupWindowSeconds() == null || rule.getDedupWindowSeconds() <= 0) {
            return false;
        }
        Boolean isNew = redisTemplate.opsForValue().setIfAbsent(
                "notif:dedup:" + fingerprint,
                "1",
                Duration.ofSeconds(rule.getDedupWindowSeconds()));
        boolean duplicated = !Boolean.TRUE.equals(isNew);
        if (duplicated) {
            log.debug("Notification deduplicated: rule={}, fingerprint={}", rule.getId(), fingerprint);
        }
        return duplicated;
    }

    private boolean isRateLimited(NotificationRule rule) {
        if (rule.getRateLimitCount() == null || rule.getRateLimitWindowSeconds() == null
                || rule.getRateLimitCount() <= 0 || rule.getRateLimitWindowSeconds() <= 0) {
            return false;
        }
        Instant since = Instant.now().minusSeconds(rule.getRateLimitWindowSeconds());
        long sentCount = logRepository.countSentByRuleIdSince(rule.getId(), since);
        boolean limited = sentCount >= rule.getRateLimitCount();
        if (limited) {
            log.debug("Notification rate-limited: rule={}, sent={}, limit={}",
                    rule.getId(), sentCount, rule.getRateLimitCount());
        }
        return limited;
    }

    private void sendAndLog(NotificationRule rule,
                            PlatformNotificationEvent event,
                            String subject,
                            String body,
                            String fingerprint) {
        try {
            channelSenderRegistry.getSender(rule.getChannel().getChannelType())
                    .send(rule.getChannel().getConfig(), subject, body);
            saveLog(rule, event, subject, body, fingerprint, NotificationStatus.SENT, null);
            log.info("Notification sent: rule={}, channel={}, eventType={}",
                    rule.getId(), rule.getChannel().getName(), event.getEventType());
        } catch (Exception e) {
            log.error("Failed to send notification: rule={}, channel={}, error={}",
                    rule.getId(), rule.getChannel().getName(), e.getMessage());
            saveLog(rule, event, subject, body, fingerprint, NotificationStatus.FAILED, e.getMessage());
        }
    }

    private String buildFingerprint(UUID ruleId, PlatformNotificationEvent event) {
        return "%s:%s:%s:%s".formatted(
                ruleId,
                event.getEventType(),
                event.getSourceType(),
                event.getSourceId() != null
                        ? event.getSourceId()
                        : "null");
    }

    private void saveLog(NotificationRule rule,
                         PlatformNotificationEvent event,
                         String subject,
                         String body,
                         String fingerprint,
                         NotificationStatus status,
                         String errorMessage) {
        var entry = NotificationLog.builder()
                .ruleId(rule.getId())
                .channelId(rule.getChannel().getId())
                .eventType(event.getEventType())
                .severity(event.getSeverity())
                .subject(subject)
                .body(body)
                .fingerprint(fingerprint)
                .sourceType(event.getSourceType())
                .sourceId(event.getSourceId())
                .experimentId(event.getExperimentId())
                .status(status)
                .errorMessage(errorMessage)
                .build();

        logRepository.saveAndFlush(entry);
    }
}
