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
public class NotificationLogResponse {

    private UUID id;
    private UUID ruleId;
    private UUID channelId;
    private String eventType;
    private String severity;
    private String subject;
    private String body;
    private String fingerprint;
    private String sourceType;
    private UUID sourceId;
    private UUID experimentId;
    private String status;
    private String errorMessage;
    private Instant createdAt;
}
