package com.halcyon.platform.learning.dto.request;

import com.halcyon.platform.common.infrastructure.web.validation.ValidEnum;
import com.halcyon.platform.learning.dto.request.CreateLearningRequest.LinkDto;
import com.halcyon.platform.learning.enums.LearningResult;
import java.util.List;
import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateLearningRequest {

    private String hypothesis;

    private String mainMetricKey;

    private String guardrailsSummary;

    @ValidEnum(enumClass = LearningResult.class)
    private String result;

    private String outcomeSummary;

    private List<String> tags;

    private List<LinkDto> links;

    private String notes;

    private Boolean isComplete;

    public LearningResult resultAsEnum() {
        return LearningResult.valueOf(result);
    }
}
