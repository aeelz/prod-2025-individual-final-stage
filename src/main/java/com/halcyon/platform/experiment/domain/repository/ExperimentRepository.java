package com.halcyon.platform.experiment.domain.repository;

import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ExperimentRepository extends JpaRepository<Experiment, UUID> {

    @Query("""
            SELECT e FROM Experiment e
            WHERE (:flagKey IS NULL OR e.featureFlag.key = :flagKey)
              AND (:status IS NULL OR e.status = :status)
              AND (:search IS NULL
                  OR e.name ILIKE CAST(:search AS string)
                  OR e.description ILIKE CAST(:search AS string))
            ORDER BY e.createdAt DESC
            """)
    Page<Experiment> findAllFiltered(
                                     @Param("flagKey") String flagKey,
                                     @Param("status") ExperimentStatus status,
                                     @Param("search") String search,
                                     Pageable pageable);

    @Query("""
            SELECT e FROM Experiment e
            WHERE e.featureFlag.key = :flagKey
              AND e.status IN :statuses
              AND e.id != :excludeId
            """)
    List<Experiment> findActiveByFlagKeyExcluding(
                                                  @Param("flagKey") String flagKey,
                                                  @Param("statuses") List<ExperimentStatus> statuses,
                                                  @Param("excludeId") UUID excludeId);

    @Query("""
            SELECT COUNT(e) > 0 FROM Experiment e
            WHERE e.featureFlag.key = :flagKey
            AND e.status IN :statuses
            """)
    boolean existsByFlagKeyAndStatusIn(
                                       @Param("flagKey") String flagKey,
                                       @Param("statuses") Collection<ExperimentStatus> statuses);

    List<Experiment> findByStatus(ExperimentStatus status);

    @Query("""
            SELECT COUNT(e) > 0 FROM Experiment e JOIN e.metrics m
            WHERE m.key = :metricKey AND e.status = :status
            """)
    boolean existsByMetricKeyAndStatus(
                                       @Param("metricKey") String metricKey,
                                       @Param("status") ExperimentStatus status);

    @Query("""
            SELECT e FROM Experiment e
            WHERE e.featureFlag.key = :flagKey
            AND e.status IN :statuses
            """)
    Optional<Experiment> findFirstByFlagKeyAndStatusIn(
                                                       @Param("flagKey") String flagKey,
                                                       @Param("statuses") Collection<ExperimentStatus> statuses);
}
