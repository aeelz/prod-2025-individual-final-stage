package com.halcyon.platform.experiment.dto.request;

import com.halcyon.platform.common.infrastructure.web.validation.ValidEnum;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springdoc.core.annotations.ParameterObject;

@ParameterObject
@Schema(description = "Параметры поиска")
public record ExperimentSearchRequest(

                                      @Parameter(description = "Фильтр по ключу флага") String flagKey,

                                      @Parameter(description = "Фильтр по статусу")
                                      @ValidEnum(enumClass = ExperimentStatus.class) String status,

                                      @Parameter(description = "Текстовый поиск") String search) {

    public ExperimentStatus statusAsEnum() {
        if (status == null)
            return null;
        return ExperimentStatus.valueOf(status);
    }
}
