package com.halcyon.platform.experiment.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ExperimentVersionResponse(

                                        UUID id,
                                        UUID experimentId,
                                        Integer version,
                                        Object configSnapshot,
                                        UUID changedById,
                                        Instant changedAt) {}
