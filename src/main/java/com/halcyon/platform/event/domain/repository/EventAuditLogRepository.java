package com.halcyon.platform.event.domain.repository;

import com.halcyon.platform.event.domain.model.EventAuditLog;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface EventAuditLogRepository extends JpaRepository<EventAuditLog, UUID> {

    long countByExperimentIdAndOutcome(UUID experimentId, String outcome);

    long countByExperimentId(UUID experimentId);

    @Query(value = """
            SELECT reason, COUNT(*) AS cnt
            FROM event_audit_log
            WHERE experiment_id = :experimentId
              AND outcome = 'REJECTED'
              AND reason IS NOT NULL
            GROUP BY reason
            ORDER BY cnt DESC
            LIMIT :lim
            """, nativeQuery = true)
    List<Object[]> findTopRejectionReasons(@Param("experimentId") UUID experimentId,
                                           @Param("lim") int lim);
}
