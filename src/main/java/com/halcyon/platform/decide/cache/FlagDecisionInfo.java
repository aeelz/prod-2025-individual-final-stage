package com.halcyon.platform.decide.cache;

import com.halcyon.platform.flag.domain.model.FeatureFlag;
import java.util.UUID;

public record FlagDecisionInfo(UUID id, String key, String defaultValue, FeatureFlag.ValueType valueType) {}
