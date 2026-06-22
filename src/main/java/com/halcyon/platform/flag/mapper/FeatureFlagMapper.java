package com.halcyon.platform.flag.mapper;

import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.flag.dto.response.FeatureFlagResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface FeatureFlagMapper {

    @Mapping(target = "defaultValue", ignore = true)
    @Mapping(target = "flagKey", source = "key")
    FeatureFlagResponse toResponse(FeatureFlag featureFlag);
}
