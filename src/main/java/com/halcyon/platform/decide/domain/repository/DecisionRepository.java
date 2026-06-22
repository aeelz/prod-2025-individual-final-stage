package com.halcyon.platform.decide.domain.repository;

import com.halcyon.platform.decide.domain.model.Decision;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface DecisionRepository extends JpaRepository<Decision, UUID> {

    @Modifying
    @Query(value = "DELETE FROM decisions WHERE id IN (SELECT id FROM decisions WHERE created_at < :cutoff LIMIT :limit)",
            nativeQuery = true)
    int deleteOlderThan(@Param("cutoff") Instant cutoff, @Param("limit") int limit);

    long countByExperimentId(UUID experimentId);

    long countByExperimentIdAndVariantId(UUID experimentId, UUID variantId);
}
