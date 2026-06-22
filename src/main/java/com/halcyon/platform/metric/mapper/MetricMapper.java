package com.halcyon.platform.metric.mapper;

import com.halcyon.platform.metric.domain.model.MetricDefinition;
import com.halcyon.platform.metric.dto.response.MetricResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface MetricMapper {

    @Mapping(target = "aggregation", ignore = true)
    MetricResponse toResponse(MetricDefinition metric);
}
