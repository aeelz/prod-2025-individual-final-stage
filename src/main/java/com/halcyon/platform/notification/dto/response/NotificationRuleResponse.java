package com.halcyon.platform.notification.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class NotificationRuleResponse {

    private UUID id;
    private String name;
    private String sourceType;
    private UUID sourceId;
    private String eventType;
    private String severityFilter;
    private UUID channelId;
    private String channelName;
    private String messageTemplate;
    private Integer rateLimitCount;
    private Integer rateLimitWindowSeconds;
    private Integer dedupWindowSeconds;
    private Boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;
}
