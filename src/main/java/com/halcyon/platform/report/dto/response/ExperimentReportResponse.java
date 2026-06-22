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
public class ExperimentReportResponse {

    private UUID experimentId;
    private String experimentName;
    private String status;
    private Instant reportFrom;
    private Instant reportTo;

    private List<VariantReport> variants;
    private List<GuardrailTriggerEntry> guardrailTriggers;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class VariantReport {

        private UUID variantId;
        private String variantKey;
        private boolean isControl;

        private Map<String, BigDecimal> metrics;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class GuardrailTriggerEntry {

        private UUID id;
        private String metricKey;
        private BigDecimal threshold;
        private Integer windowSeconds;
        private BigDecimal actualValue;
        private String action;
        private Instant triggeredAt;
    }
}
