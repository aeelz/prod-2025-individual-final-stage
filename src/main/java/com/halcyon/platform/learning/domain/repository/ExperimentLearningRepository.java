package com.halcyon.platform.learning.domain.repository;

import com.halcyon.platform.learning.domain.model.ExperimentLearning;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExperimentLearningRepository extends JpaRepository<ExperimentLearning, UUID> {

    Optional<ExperimentLearning> findByExperimentId(UUID experimentId);

    boolean existsByExperimentId(UUID experimentId);

    boolean existsByExperimentIdAndIsCompleteTrue(UUID experimentId);

    @Query(value = """
            SELECT el.* FROM experiment_learnings el
            JOIN experiments e ON e.id = el.experiment_id
            WHERE (CAST(:query AS text) IS NULL OR (
                lower(el.hypothesis) LIKE lower(concat('%', :query, '%'))
                OR lower(el.notes) LIKE lower(concat('%', :query, '%'))
                OR lower(el.outcome_summary) LIKE lower(concat('%', :query, '%'))
                OR lower(e.name) LIKE lower(concat('%', :query, '%'))
                OR lower(el.tags::text) LIKE lower(concat('%', :query, '%'))
            ))
            AND (CAST(:result AS text) IS NULL OR el.result = :result)
            AND (CAST(:mainMetricKey AS text) IS NULL OR el.main_metric_key = :mainMetricKey)
            AND (CAST(:ownerId AS uuid) IS NULL OR el.created_by = :ownerId)
            AND (CAST(:from AS timestamptz) IS NULL OR el.created_at >= :from)
            AND (CAST(:to AS timestamptz) IS NULL OR el.created_at < :to)
            AND (CAST(:flagKey AS text) IS NULL OR e.flag_key = :flagKey)
            ORDER BY el.created_at DESC
            """, nativeQuery = true)
    List<ExperimentLearning> search(
                                    @Param("query") String query,
                                    @Param("result") String result,
                                    @Param("mainMetricKey") String mainMetricKey,
                                    @Param("ownerId") UUID ownerId,
                                    @Param("from") Instant from,
                                    @Param("to") Instant to,
                                    @Param("flagKey") String flagKey);

    @Query("""
            SELECT l FROM ExperimentLearning l
            JOIN l.createdBy cb
            WHERE l.experimentId <> :experimentId
            AND (:flagKey IS NULL OR EXISTS (
                SELECT 1 FROM Experiment e
                WHERE e.id = l.experimentId AND e.featureFlag.key = :flagKey
            ))
            ORDER BY l.createdAt DESC
            """)
    List<ExperimentLearning> findSimilarByFlagKey(
                                                  @Param("experimentId") UUID experimentId,
                                                  @Param("flagKey") String flagKey);

    @Query("""
            SELECT l FROM ExperimentLearning l
            WHERE l.experimentId <> :excludedId
            AND l.mainMetricKey = :mainMetricKey
            ORDER BY l.createdAt DESC
            """)
    List<ExperimentLearning> findByMainMetricKey(
                                                 @Param("excludedId") UUID excludedId,
                                                 @Param("mainMetricKey") String mainMetricKey);

    @Query(value = """
            SELECT DISTINCT el.*
            FROM experiment_learnings el
            WHERE el.experiment_id <> :experimentId
            AND el.tags IS NOT NULL
            AND EXISTS (
                SELECT 1
                FROM jsonb_array_elements_text(el.tags::jsonb) AS t
                WHERE t.value IN (
                    SELECT jsonb_array_elements_text(
                        (SELECT src.tags::jsonb
                         FROM experiment_learnings src
                         WHERE src.experiment_id = :experimentId
                         AND src.tags IS NOT NULL
                         LIMIT 1)
                    )
                )
            )
            ORDER BY el.created_at DESC
            """, nativeQuery = true)
    List<ExperimentLearning> findSimilarByTags(@Param("experimentId") UUID experimentId);

    @Query("""
            SELECT DISTINCT l FROM ExperimentLearning l
            WHERE l.experimentId <> :experimentId
            AND EXISTS (
                SELECT 1 FROM Guardrail g
                WHERE g.experiment.id = l.experimentId
                AND g.metricKey IN (
                    SELECT g2.metricKey FROM Guardrail g2
                    WHERE g2.experiment.id = :experimentId
                )
            )
            ORDER BY l.createdAt DESC
            """)
    List<ExperimentLearning> findSimilarByGuardrailMetric(@Param("experimentId") UUID experimentId);

    @Query("""
            SELECT DISTINCT l FROM ExperimentLearning l
            WHERE l.experimentId <> :experimentId
            AND (SELECT COUNT(v) FROM Variant v WHERE v.experiment.id = l.experimentId) = :variantCount
            ORDER BY l.createdAt DESC
            """)
    List<ExperimentLearning> findSimilarByVariantCount(
                                                       @Param("experimentId") UUID experimentId,
                                                       @Param("variantCount") long variantCount);
}
