package com.halcyon.platform.event.domain.repository;

import com.halcyon.platform.event.domain.model.Event;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface EventRepository extends JpaRepository<Event, UUID> {

    boolean existsByEventId(UUID eventId);

    boolean existsByEventTypeAndDecisionId(String eventType, UUID decisionId);

    @Modifying
    @Query("UPDATE Event e SET e.exposureConfirmed = true WHERE e.decisionId = :decisionId AND e.exposureConfirmed = false")
    int confirmExposureByDecisionId(@Param("decisionId") UUID decisionId);

    // requiresExposure: 1 = filter to exposure_confirmed=true, 0 = count all
    @Query(value = """
            SELECT COUNT(*) FROM events
            WHERE experiment_id = :experimentId
              AND (:variantId IS NULL OR variant_id = :variantId)
              AND event_type = :eventType
              AND event_timestamp >= :since
              AND (CAST(:to AS timestamptz) IS NULL OR event_timestamp < :to)
              AND (:requiresExposure = 0 OR exposure_confirmed = TRUE)
            """, nativeQuery = true)
    long countByExperiment(
                           @Param("experimentId") UUID experimentId,
                           @Param("variantId") UUID variantId,
                           @Param("eventType") String eventType,
                           @Param("since") Instant since,
                           @Param("to") Instant to,
                           @Param("requiresExposure") int requiresExposure);

    // requiresExposure: 1 = filter to exposure_confirmed=true, 0 = count all
    @Query(value = """
            SELECT AVG(CAST(properties ->> :field AS DOUBLE PRECISION)) FROM events
            WHERE experiment_id = :experimentId
              AND (:variantId IS NULL OR variant_id = :variantId)
              AND event_type = :eventType
              AND event_timestamp >= :since
              AND (CAST(:to AS timestamptz) IS NULL OR event_timestamp < :to)
              AND properties::jsonb ->> :field IS NOT NULL
              AND (:requiresExposure = 0 OR exposure_confirmed = TRUE)
            """, nativeQuery = true)
    BigDecimal avgField(
                        @Param("experimentId") UUID experimentId,
                        @Param("variantId") UUID variantId,
                        @Param("eventType") String eventType,
                        @Param("field") String field,
                        @Param("since") Instant since,
                        @Param("to") Instant to,
                        @Param("requiresExposure") int requiresExposure);

    // Time-series: count per DATE_TRUNC bucket. Returns Object[]{Timestamp bucket, Long count}.
    @Query(value = """
            SELECT DATE_TRUNC(:granularity, event_timestamp) AS bucket,
                   COUNT(*) AS cnt
            FROM events
            WHERE experiment_id = :experimentId
              AND (:variantId IS NULL OR variant_id = :variantId)
              AND event_type = :eventType
              AND event_timestamp >= :since
              AND (CAST(:to AS timestamptz) IS NULL OR event_timestamp < :to)
              AND (:requiresExposure = 0 OR exposure_confirmed = TRUE)
            GROUP BY bucket
            ORDER BY bucket
            """, nativeQuery = true)
    List<Object[]> countByExperimentPerBucket(
                                              @Param("experimentId") UUID experimentId,
                                              @Param("variantId") UUID variantId,
                                              @Param("eventType") String eventType,
                                              @Param("since") Instant since,
                                              @Param("to") Instant to,
                                              @Param("granularity") String granularity,
                                              @Param("requiresExposure") int requiresExposure);

    // Time-series: avg of numeric field per bucket. Returns Object[]{Timestamp bucket, Double avg}.
    @Query(value = """
            SELECT DATE_TRUNC(:granularity, event_timestamp) AS bucket,
                   AVG(CAST(properties ->> :field AS DOUBLE PRECISION)) AS avg_val
            FROM events
            WHERE experiment_id = :experimentId
              AND (:variantId IS NULL OR variant_id = :variantId)
              AND event_type = :eventType
              AND event_timestamp >= :since
              AND (CAST(:to AS timestamptz) IS NULL OR event_timestamp < :to)
              AND properties::jsonb ->> :field IS NOT NULL
              AND (:requiresExposure = 0 OR exposure_confirmed = TRUE)
            GROUP BY bucket
            ORDER BY bucket
            """, nativeQuery = true)
    List<Object[]> avgFieldPerBucket(
                                     @Param("experimentId") UUID experimentId,
                                     @Param("variantId") UUID variantId,
                                     @Param("eventType") String eventType,
                                     @Param("field") String field,
                                     @Param("since") Instant since,
                                     @Param("to") Instant to,
                                     @Param("granularity") String granularity,
                                     @Param("requiresExposure") int requiresExposure);

    @Modifying
    @Query(value = "DELETE FROM events WHERE id IN (SELECT id FROM events WHERE event_timestamp < :cutoff LIMIT :limit)",
            nativeQuery = true)
    int deleteOlderThan(@Param("cutoff") Instant cutoff, @Param("limit") int limit);

    long countByExperimentId(UUID experimentId);

    long countByExperimentIdAndExposureConfirmed(UUID experimentId, Boolean exposureConfirmed);

    @Query(value = """
            SELECT properties ->> :propertyKey AS segment_value,
                   variant_id,
                   event_type,
                   COUNT(*) AS event_count
            FROM events
            WHERE experiment_id = :experimentId
              AND event_timestamp >= :since
              AND (CAST(:to AS timestamptz) IS NULL OR event_timestamp < :to)
              AND properties ->> :propertyKey IS NOT NULL
            GROUP BY segment_value, variant_id, event_type
            ORDER BY segment_value, variant_id
            """, nativeQuery = true)
    List<Object[]> countBySegment(@Param("experimentId") UUID experimentId,
                                  @Param("propertyKey") String propertyKey,
                                  @Param("since") Instant since,
                                  @Param("to") Instant to);

    @Query(value = """
            SELECT DISTINCT k
            FROM events, jsonb_object_keys(properties::jsonb) AS k
            WHERE experiment_id = :experimentId
              AND properties IS NOT NULL
            ORDER BY k
            """, nativeQuery = true)
    List<String> findDistinctPropertyKeys(@Param("experimentId") UUID experimentId);

    @Query(value = """
            SELECT AVG(EXTRACT(EPOCH FROM (received_at - event_timestamp)) * 1000)
            FROM events
            WHERE experiment_id = :experimentId
              AND received_at IS NOT NULL
              AND event_timestamp IS NOT NULL
            """, nativeQuery = true)
    BigDecimal avgDeliveryLatencyMs(@Param("experimentId") UUID experimentId);

    @Query(value = """
            SELECT PERCENTILE_CONT(0.95) WITHIN GROUP (
                ORDER BY EXTRACT(EPOCH FROM (received_at - event_timestamp)) * 1000
            )
            FROM events
            WHERE experiment_id = :experimentId
              AND received_at IS NOT NULL
              AND event_timestamp IS NOT NULL
            """, nativeQuery = true)
    BigDecimal p95DeliveryLatencyMs(@Param("experimentId") UUID experimentId);
}
