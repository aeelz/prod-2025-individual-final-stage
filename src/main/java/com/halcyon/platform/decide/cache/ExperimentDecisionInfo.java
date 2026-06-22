package com.halcyon.platform.decide.cache;

import com.halcyon.platform.experiment.enums.ExperimentStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ExperimentDecisionInfo(
                                     UUID id,
                                     ExperimentStatus status,
                                     BigDecimal trafficPercentage,
                                     List<String> conflictDomains,
                                     Integer priority,
                                     BigDecimal bid,
                                     String salt,
                                     String targetingRules,
                                     List<VariantDecisionInfo> variants) {}
