package com.halcyon.platform.flag.dto.response;

import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FeatureFlagResponse {

    private UUID id;
    private String flagKey;
    private String valueType;
    private Object defaultValue;
    private String description;
    private Instant createdAt;
    private Instant updatedAt;
}
