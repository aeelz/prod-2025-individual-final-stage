package com.halcyon.platform.notification.dto.request;

import com.halcyon.platform.common.infrastructure.web.validation.ValidEnum;
import com.halcyon.platform.notification.enums.NotificationEventType;
import com.halcyon.platform.notification.enums.NotificationSeverity;
import com.halcyon.platform.notification.enums.SourceType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Schema(description = "Request to update a notification rule")
public record UpdateNotificationRuleRequest(

                                            @Schema(description = "Rule name")
                                            @Size(max = 255, message = "name must not exceed 255 characters") String name,

                                            @Schema(description = "Source type: EXPERIMENT, FLAG, OWNER, ALL")
                                            @ValidEnum(enumClass = SourceType.class) String sourceType,

                                            @Schema(description = "Source ID") UUID sourceId,

                                            @Schema(description = "Event type to match")
                                            @ValidEnum(enumClass = NotificationEventType.class) String eventType,

                                            @Schema(description = "Minimum severity to trigger")
                                            @ValidEnum(enumClass = NotificationSeverity.class) String severityFilter,

                                            @Schema(description = "Channel ID") UUID channelId,

                                            @Schema(description = "Message template") String messageTemplate,

                                            @Schema(description = "Max notifications per window") Integer rateLimitCount,

                                            @Schema(description = "Rate limit window in seconds") Integer rateLimitWindowSeconds,

                                            @Schema(description = "Deduplication window in seconds") Integer dedupWindowSeconds,

                                            @Schema(description = "Whether the rule is active") Boolean isActive) {

    public SourceType sourceTypeAsEnum() {
        return SourceType.valueOf(sourceType);
    }

    public NotificationSeverity severityFilterAsEnum() {
        return NotificationSeverity.valueOf(severityFilter);
    }

    public NotificationEventType eventTypeAsEnum() {
        return NotificationEventType.valueOf(eventType);
    }
}
