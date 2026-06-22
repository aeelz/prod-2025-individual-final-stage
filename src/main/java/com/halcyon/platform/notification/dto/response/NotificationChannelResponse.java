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
public class NotificationChannelResponse {

    private UUID id;
    private String name;
    private String channelType;
    private String config;
    private Boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;
}
