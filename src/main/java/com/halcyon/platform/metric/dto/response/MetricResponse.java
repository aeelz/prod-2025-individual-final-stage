package com.halcyon.platform.metric.dto.response;

import java.time.Instant;
import java.util.UUID;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class MetricResponse {

    private UUID id;
    private String metricKey;
    private String name;
    private String description;
    private Object aggregation;
    private Boolean requiresExposure;
    private Instant createdAt;
}
