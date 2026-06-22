package com.halcyon.platform.notification.event;

import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.notification.enums.NotificationEventType;
import com.halcyon.platform.notification.enums.NotificationSeverity;
import com.halcyon.platform.notification.enums.SourceType;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventPublisher {

    private final ApplicationEventPublisher applicationEventPublisher;

    public void publishLifecycleEvent(Experiment experiment, NotificationEventType eventType) {
        PlatformNotificationEvent event = buildBaseEvent(experiment, eventType, resolveSeverity(eventType))
                .build();

        log.debug("Publishing lifecycle notification: type={}, experiment={}", eventType, experiment.getId());
        applicationEventPublisher.publishEvent(event);
    }

    public void publishGuardrailEvent(Experiment experiment,
                                      String metricKey,
                                      String threshold,
                                      String actualValue,
                                      String action) {
        PlatformNotificationEvent event = buildBaseEvent(
                experiment, NotificationEventType.GUARDRAIL_TRIGGERED, NotificationSeverity.CRITICAL)
                        .metadata(Map.of(
                                "metricKey", metricKey,
                                "threshold", threshold,
                                "actualValue", actualValue,
                                "action", action))
                        .build();

        log.debug("Publishing guardrail notification: experiment={}, metric={}", experiment.getId(), metricKey);
        applicationEventPublisher.publishEvent(event);
    }

    private PlatformNotificationEvent.PlatformNotificationEventBuilder buildBaseEvent(
                                                                                      Experiment experiment,
                                                                                      NotificationEventType eventType,
                                                                                      NotificationSeverity severity) {
        return PlatformNotificationEvent.builder()
                .eventType(eventType)
                .severity(severity)
                .sourceType(SourceType.EXPERIMENT)
                .sourceId(experiment.getId())
                .ownerId(experiment.getOwner().getId())
                .experimentId(experiment.getId())
                .experimentName(experiment.getName())
                .flagKey(experiment.getFeatureFlag().getKey());
    }

    private NotificationSeverity resolveSeverity(NotificationEventType eventType) {
        return switch (eventType) {
            case EXPERIMENT_ROLLBACK, GUARDRAIL_TRIGGERED, DATA_QUALITY_ALERT -> NotificationSeverity.CRITICAL;
            case EXPERIMENT_PAUSED, EXPERIMENT_REJECTED -> NotificationSeverity.WARNING;
            default -> NotificationSeverity.INFO;
        };
    }
}
