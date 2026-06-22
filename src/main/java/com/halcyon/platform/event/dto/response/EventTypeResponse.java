package com.halcyon.platform.event.dto.response;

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
public class EventTypeResponse {

    private UUID id;
    private String eventKey;
    private String name;
    private String description;
    private Object requiredFields;
    private Boolean requiresExposure;
    private Boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;
}
