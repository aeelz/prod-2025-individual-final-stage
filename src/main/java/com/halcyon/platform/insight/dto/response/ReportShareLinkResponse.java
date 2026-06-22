package com.halcyon.platform.insight.dto.response;

import java.time.Instant;
import java.util.UUID;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReportShareLinkResponse {

    private UUID token;
    private UUID experimentId;
    private Instant from;
    private Instant to;
    private Instant createdAt;
    private String shareUrl;
}
