package com.halcyon.platform.notification.dto.request;

import com.halcyon.platform.common.infrastructure.web.validation.ValidEnum;
import com.halcyon.platform.notification.enums.NotificationEventType;
import com.halcyon.platform.notification.enums.NotificationSeverity;
import com.halcyon.platform.notification.enums.SourceType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Schema(description = "Request to create a notification rule")
public record CreateNotificationRuleRequest(

                                            @Schema(description = "Rule name", example = "Alert on guardrail trigger")
                                            @NotBlank(message = "name is required")
                                            @Size(max = 255, message = "name must not exceed 255 characters") String name,

                                            @Schema(description = "Source type: EXPERIMENT, FLAG, OWNER, ALL", example = "ALL")
                                            @NotBlank(message = "sourceType is required")
                                            @ValidEnum(enumClass = SourceType.class) String sourceType,

                                            @Schema(description = "Source ID (experiment/flag/owner UUID), optional for ALL") UUID sourceId,

                                            @Schema(description = "Event type to match", example = "GUARDRAIL_TRIGGERED")
                                            @NotBlank(message = "eventType is required")
                                            @ValidEnum(enumClass = NotificationEventType.class) String eventType,

                                            @Schema(description = "Minimum severity to trigger: INFO, WARNING, CRITICAL")
                                            @ValidEnum(enumClass = NotificationSeverity.class) String severityFilter,

                                            @Schema(description = "Channel ID to send to")
                                            @NotNull(message = "channelId is required") UUID channelId,

                                            @Schema(description = "Message template with {{placeholders}}") String messageTemplate,

                                            @Schema(description = "Max notifications per window") Integer rateLimitCount,

                                            @Schema(description = "Rate limit window in seconds") Integer rateLimitWindowSeconds,

                                            @Schema(description = "Deduplication window in seconds") Integer dedupWindowSeconds) {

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
