package com.halcyon.platform.learning.dto.response;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
public record LearningChangeLogResponse(

                                        UUID id,
                                        UUID learningId,
                                        UUID changedById,
                                        Instant changedAt,
                                        String action,
                                        Object oldSnapshot,
                                        Object newSnapshot) {}
