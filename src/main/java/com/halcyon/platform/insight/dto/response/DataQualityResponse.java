package com.halcyon.platform.insight.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataQualityResponse {

    private long totalEvents;
    private long acceptedEvents;
    private long rejectedEvents;
    private long duplicateEvents;
    private BigDecimal rejectionRate;
    private BigDecimal duplicateRate;
    private BigDecimal attributionCompleteness;
    private BigDecimal avgDeliveryLatencyMs;
    private BigDecimal p95DeliveryLatencyMs;
    private List<ReasonCount> topRejectionReasons;
    private List<VariantSkew> trafficSkew;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReasonCount {

        private String reason;
        private long count;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class VariantSkew {

        private UUID variantId;
        private String variantKey;
        private boolean isControl;
        private BigDecimal expectedPercent;
        private BigDecimal actualPercent;
        private BigDecimal skewPercent;
    }
}
