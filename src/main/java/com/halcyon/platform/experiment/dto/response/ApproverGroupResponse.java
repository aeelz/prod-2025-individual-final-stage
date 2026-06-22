package com.halcyon.platform.experiment.dto.response;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record ApproverGroupResponse(
                                    UUID id,
                                    UUID experimenterId,
                                    int minApprovals,
                                    Set<UUID> approverIds,
                                    Instant createdAt) {}
