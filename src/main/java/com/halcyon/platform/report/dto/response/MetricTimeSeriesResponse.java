package com.halcyon.platform.report.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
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
public class MetricTimeSeriesResponse {

    private UUID experimentId;
    private String experimentName;
    private String granularity;
    private Instant reportFrom;
    private Instant reportTo;

    private List<MetricSeries> series;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class MetricSeries {

        private String metricKey;
        private boolean isPrimary;
        private List<Bucket> buckets;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Bucket {

        private Instant bucketStart;
        private Map<String, BigDecimal> variants;
    }
}
