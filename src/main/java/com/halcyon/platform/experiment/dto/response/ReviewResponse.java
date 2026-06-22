package com.halcyon.platform.experiment.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ReviewResponse(

                             UUID id,
                             UUID reviewerId,
                             Integer experimentVersion,
                             String decision,
                             String comment,
                             Instant createdAt) {}
