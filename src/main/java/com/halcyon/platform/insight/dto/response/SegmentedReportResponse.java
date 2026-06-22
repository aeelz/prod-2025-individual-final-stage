package com.halcyon.platform.insight.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SegmentedReportResponse {

    private UUID experimentId;
    private String segmentKey;
    private List<Segment> segments;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Segment {

        private String segmentValue;
        private List<VariantMetrics> variants;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class VariantMetrics {

        private UUID variantId;
        private String variantKey;
        @JsonProperty("isControl")
        private boolean isControl;
        private Map<String, BigDecimal> metrics;
    }
}
