package com.halcyon.platform.experiment.dto.request;

import com.halcyon.platform.common.infrastructure.web.validation.ValidEnum;
import com.halcyon.platform.experiment.domain.model.ExperimentReview;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Запрос на ревью эксперимента")
public record ReviewRequest(

                            @Schema(description = "Решение апрувера",
                                    example = "APPROVED",
                                    allowableValues = {
                                            "APPROVED",
                                            "CHANGES_REQUESTED",
                                            "REJECTED" })
                            @NotNull(message = "Decision is required")
                            @ValidEnum(enumClass = ExperimentReview.Decision.class) String decision,

                            @Schema(description = "Комментарий (обязателен при CHANGES_REQUESTED / REJECTED)") String comment){

    public ExperimentReview.Decision decisionAsEnum() {
        return ExperimentReview.Decision.valueOf(decision);
    }
}
