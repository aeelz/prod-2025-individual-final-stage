package com.halcyon.platform.experiment.dto.response;

import com.halcyon.platform.iam.dto.response.PageMeta;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.data.domain.Page;

@Schema(description = "Постраничный список experiments")
public record ExperimentListResponse(

                                     List<ExperimentResponse> content,
                                     PageMeta page) {

    public static ExperimentListResponse of(Page<ExperimentResponse> page) {
        return new ExperimentListResponse(page.getContent(), PageMeta.of(page));
    }
}
