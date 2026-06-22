package com.halcyon.platform.insight.service;

import com.halcyon.platform.report.dto.response.ExperimentReportResponse;
import com.halcyon.platform.report.service.ReportService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ExportService {

    private final ReportService reportService;

    @Transactional(readOnly = true)
    public String exportReportCsv(UUID experimentId, Instant from, Instant to) {
        ExperimentReportResponse report = reportService.getReport(experimentId, from, to);

        StringBuilder csv = new StringBuilder();
        csv.append("variant_key,is_control,metric_key,value\n");

        for (ExperimentReportResponse.VariantReport variant : report.getVariants()) {
            if (variant.getMetrics() == null) {
                continue;
            }
            for (Map.Entry<String, BigDecimal> entry : variant.getMetrics().entrySet()) {
                csv.append(escapeCsv(variant.getVariantKey()))
                        .append(',')
                        .append(variant.isControl())
                        .append(',')
                        .append(escapeCsv(entry.getKey()))
                        .append(',')
                        .append(entry.getValue() != null
                                ? entry.getValue().toPlainString()
                                : "")
                        .append('\n');
            }
        }
        return csv.toString();
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
