package com.halcyon.platform.experiment.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record GuardrailResponse(

                                UUID id,
                                String metricKey,
                                BigDecimal threshold,
                                Integer windowSeconds,
                                String action) {}
