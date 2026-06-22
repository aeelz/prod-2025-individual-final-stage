package com.halcyon.platform.flag.dto.response;

import com.halcyon.platform.iam.dto.response.PageMeta;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.data.domain.Page;

@Schema(description = "Постраничный список feature flags")
public record FeatureFlagListResponse(

                                      List<FeatureFlagResponse> content,

                                      PageMeta page) {

    public static FeatureFlagListResponse of(Page<FeatureFlagResponse> page) {
        return new FeatureFlagListResponse(page.getContent(), PageMeta.of(page));
    }
}
