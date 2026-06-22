package com.halcyon.platform.decide.cache;

import java.math.BigDecimal;
import java.util.UUID;

public record VariantDecisionInfo(UUID id, String key, String value, BigDecimal weight, boolean control) {}
