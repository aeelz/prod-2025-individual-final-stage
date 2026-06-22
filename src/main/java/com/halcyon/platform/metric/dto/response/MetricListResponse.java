package com.halcyon.platform.metric.dto.response;

import com.halcyon.platform.iam.dto.response.PageMeta;
import java.util.List;
import org.springframework.data.domain.Page;

public record MetricListResponse(

                                 List<MetricResponse> content,
                                 PageMeta page) {

    public static MetricListResponse of(Page<MetricResponse> page) {
        return new MetricListResponse(page.getContent(), PageMeta.of(page));
    }
}
