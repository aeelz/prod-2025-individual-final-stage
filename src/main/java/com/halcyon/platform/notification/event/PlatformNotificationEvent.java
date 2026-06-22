package com.halcyon.platform.notification.event;

import com.halcyon.platform.notification.enums.NotificationEventType;
import com.halcyon.platform.notification.enums.NotificationSeverity;
import com.halcyon.platform.notification.enums.SourceType;
import java.util.Map;
import java.util.UUID;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlatformNotificationEvent {

    private NotificationEventType eventType;
    private NotificationSeverity severity;
    private SourceType sourceType;
    private UUID sourceId;
    private UUID ownerId;
    private UUID experimentId;
    private String experimentName;
    private String flagKey;
    private Map<String, String> metadata;
}
