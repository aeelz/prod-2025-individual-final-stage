package com.halcyon.platform.notification.domain.repository;

import com.halcyon.platform.notification.domain.model.NotificationLog;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, UUID> {

    boolean existsByFingerprintAndCreatedAtAfter(String fingerprint, Instant after);

    @Query("""
            SELECT COUNT(l) FROM NotificationLog l
            WHERE l.ruleId = :ruleId
              AND l.status = 'SENT'
              AND l.createdAt > :since
            """)
    long countSentByRuleIdSince(@Param("ruleId") UUID ruleId, @Param("since") Instant since);

    Page<NotificationLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<NotificationLog> findByExperimentIdOrderByCreatedAtDesc(UUID experimentId, Pageable pageable);
}
