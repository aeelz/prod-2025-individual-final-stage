package com.halcyon.platform.metric.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.event.domain.repository.EventRepository;
import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.metric.domain.model.MetricDefinition;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class MetricCalculationService {

    private final ObjectMapper objectMapper;
    private final EventRepository eventRepository;

    // ── Aggregate (single value over the whole range) ──────────────────────

    public BigDecimal compute(Experiment experiment, MetricDefinition metric, Instant since) {
        return computeInternal(experiment.getId(), null, metric, since, null);
    }

    public BigDecimal computeForVariant(
                                        Experiment experiment,
                                        UUID variantId,
                                        MetricDefinition metric,
                                        Instant from,
                                        Instant to) {
        return computeInternal(experiment.getId(), variantId, metric, from, to);
    }

    private BigDecimal computeInternal(
                                       UUID experimentId,
                                       UUID variantId,
                                       MetricDefinition metric,
                                       Instant since,
                                       Instant to) {
        try {
            JsonNode aggregation = objectMapper.readTree(metric.getAggregation());
            String type = aggregation.has("type")
                    ? aggregation.get("type").asText()
                    : "count";
            int attributed = toAttributed(metric);

            return switch (type) {
                case "count" -> computeCount(experimentId, variantId, aggregation, since, to, attributed);
                case "ratio" -> computeRatio(experimentId, variantId, aggregation, since, to, attributed);
                case "average" -> computeAverage(experimentId, variantId, aggregation, since, to, attributed);
                default -> {
                    log.warn("Unknown aggregation type '{}' for metric '{}'", type, metric.getMetricKey());
                    yield null;
                }
            };
        } catch (Exception e) {
            log.error("Failed to compute metric '{}': {}", metric.getMetricKey(), e.getMessage());
            return null;
        }
    }

    private BigDecimal computeCount(
                                    UUID experimentId,
                                    UUID variantId,
                                    JsonNode aggregation,
                                    Instant since,
                                    Instant to,
                                    int attributed) {
        String eventType = aggregation.get("event").asText();
        long count = eventRepository.countByExperiment(
                experimentId, variantId, eventType, since, to, attributed);
        return BigDecimal.valueOf(count);
    }

    private BigDecimal computeRatio(
                                    UUID experimentId,
                                    UUID variantId,
                                    JsonNode aggregation,
                                    Instant since,
                                    Instant to,
                                    int attributed) {
        String numeratorEvent = aggregation.get("numerator_event").asText();
        String denominatorEvent = aggregation.get("denominator_event").asText();

        long numerator = eventRepository.countByExperiment(
                experimentId, variantId, numeratorEvent, since, to, attributed);
        long denominator = eventRepository.countByExperiment(
                experimentId, variantId, denominatorEvent, since, to, attributed);

        if (denominator == 0)
            return BigDecimal.ZERO;
        return BigDecimal.valueOf(numerator)
                .divide(BigDecimal.valueOf(denominator), 6, RoundingMode.HALF_UP);
    }

    private BigDecimal computeAverage(
                                      UUID experimentId,
                                      UUID variantId,
                                      JsonNode aggregation,
                                      Instant since,
                                      Instant to,
                                      int attributed) {
        String eventType = aggregation.get("event").asText();
        String field = aggregation.get("field").asText();
        return eventRepository.avgField(
                experimentId, variantId, eventType, field, since, to, attributed);
    }

    // ── Time-series (per-bucket values) ────────────────────────────────────

    /**
     * Returns per-bucket metric values for one variant, keyed by bucket start (Instant).
     * Only buckets with at least one matching event are included.
     *
     * @param granularity "day" or "hour" — passed directly to PostgreSQL DATE_TRUNC
     */
    public Map<Instant, BigDecimal> computeTimeSeriesForVariant(
                                                                Experiment experiment,
                                                                UUID variantId,
                                                                MetricDefinition metric,
                                                                Instant from,
                                                                Instant to,
                                                                String granularity) {
        try {
            JsonNode aggregation = objectMapper.readTree(metric.getAggregation());
            String type = aggregation.has("type")
                    ? aggregation.get("type").asText()
                    : "count";
            int attributed = toAttributed(metric);

            return switch (type) {
                case "count" -> countTimeSeries(
                        experiment.getId(), variantId, aggregation, from, to, granularity, attributed);
                case "ratio" -> ratioTimeSeries(
                        experiment.getId(), variantId, aggregation, from, to, granularity, attributed);
                case "average" -> avgTimeSeries(
                        experiment.getId(), variantId, aggregation, from, to, granularity, attributed);
                default -> {
                    log.warn("Unknown aggregation type '{}' for metric '{}'", type, metric.getMetricKey());
                    yield Map.of();
                }
            };
        } catch (Exception e) {
            log.error("Failed to compute time-series for metric '{}': {}",
                    metric.getMetricKey(), e.getMessage());
            return Map.of();
        }
    }

    private Map<Instant, BigDecimal> countTimeSeries(
                                                     UUID experimentId,
                                                     UUID variantId,
                                                     JsonNode aggregation,
                                                     Instant since,
                                                     Instant to,
                                                     String granularity,
                                                     int attributed) {
        String eventType = aggregation.get("event").asText();
        return parseCounts(eventRepository.countByExperimentPerBucket(
                experimentId, variantId, eventType, since, to, granularity, attributed));
    }

    private Map<Instant, BigDecimal> ratioTimeSeries(
                                                     UUID experimentId,
                                                     UUID variantId,
                                                     JsonNode aggregation,
                                                     Instant since,
                                                     Instant to,
                                                     String granularity,
                                                     int attributed) {
        String numeratorEvent = aggregation.get("numerator_event").asText();
        String denominatorEvent = aggregation.get("denominator_event").asText();

        Map<Instant, BigDecimal> numerators = parseCounts(eventRepository.countByExperimentPerBucket(
                experimentId, variantId, numeratorEvent, since, to, granularity, attributed));
        Map<Instant, BigDecimal> denominators = parseCounts(eventRepository.countByExperimentPerBucket(
                experimentId, variantId, denominatorEvent, since, to, granularity, attributed));

        Map<Instant, BigDecimal> result = new LinkedHashMap<>();
        for (Map.Entry<Instant, BigDecimal> entry : numerators.entrySet()) {
            BigDecimal denom = denominators.getOrDefault(entry.getKey(), BigDecimal.ZERO);
            BigDecimal ratio = denom.compareTo(BigDecimal.ZERO) == 0
                    ? BigDecimal.ZERO
                    : entry.getValue().divide(denom, 6, RoundingMode.HALF_UP);
            result.put(entry.getKey(), ratio);
        }
        return result;
    }

    private Map<Instant, BigDecimal> avgTimeSeries(
                                                   UUID experimentId,
                                                   UUID variantId,
                                                   JsonNode aggregation,
                                                   Instant since,
                                                   Instant to,
                                                   String granularity,
                                                   int attributed) {
        String eventType = aggregation.get("event").asText();
        String field = aggregation.get("field").asText();
        return parseAvgs(eventRepository.avgFieldPerBucket(
                experimentId, variantId, eventType, field, since, to, granularity, attributed));
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    /** 1 = filter to exposure_confirmed=true; 0 = count all events. */
    static int toAttributed(MetricDefinition metric) {
        return Boolean.TRUE.equals(metric.getRequiresExposure())
                ? 1
                : 0;
    }

    static Map<Instant, BigDecimal> parseCounts(List<Object[]> rows) {
        Map<Instant, BigDecimal> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            result.put(toInstant(row[0]), BigDecimal.valueOf(((Number) row[1]).longValue()));
        }
        return result;
    }

    static Map<Instant, BigDecimal> parseAvgs(List<Object[]> rows) {
        Map<Instant, BigDecimal> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            if (row[1] == null)
                continue;
            result.put(toInstant(row[0]),
                    new BigDecimal(row[1].toString()).setScale(6, RoundingMode.HALF_UP));
        }
        return result;
    }

    static Instant toInstant(Object obj) {
        if (obj instanceof java.sql.Timestamp ts)
            return ts.toInstant();
        if (obj instanceof java.time.OffsetDateTime odt)
            return odt.toInstant();
        if (obj instanceof java.time.LocalDateTime ldt)
            return ldt.toInstant(java.time.ZoneOffset.UTC);
        throw new IllegalArgumentException("Unsupported timestamp type: " + obj.getClass());
    }
}
