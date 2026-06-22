package com.halcyon.platform.experiment.dto.request;

import com.halcyon.platform.common.infrastructure.web.validation.ValidEnum;
import com.halcyon.platform.experiment.domain.model.Experiment;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;

@Schema(description = "Запрос на завершение эксперимента с указанием итога")
public record CompleteExperimentRequest(

                                        @Schema(description = "Итог эксперимента",
                                                example = "ROLLOUT_WINNER",
                                                allowableValues = {
                                                        "ROLLOUT_WINNER",
                                                        "ROLLBACK",
                                                        "NO_EFFECT" })
                                        @NotBlank(message = "Outcome is required")
                                        @ValidEnum(enumClass = Experiment.Outcome.class) String outcome,

                                        @Schema(description = "Комментарий с обоснованием решения")
                                        @NotBlank(message = "Comment is required for experiment completion") String comment,

                                        @Schema(description = "ID победившего варианта (обязателен при outcome=ROLLOUT_WINNER)") UUID winnerVariantId){

    public Experiment.Outcome outcomeAsEnum() {
        return Experiment.Outcome.valueOf(outcome.toUpperCase());
    }
}
