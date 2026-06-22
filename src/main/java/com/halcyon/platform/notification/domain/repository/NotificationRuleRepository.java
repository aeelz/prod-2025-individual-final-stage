package com.halcyon.platform.notification.domain.repository;

import com.halcyon.platform.notification.domain.model.NotificationRule;
import com.halcyon.platform.notification.enums.NotificationEventType;
import com.halcyon.platform.notification.enums.SourceType;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRuleRepository extends JpaRepository<NotificationRule, UUID> {

    @Query("""
            SELECT r FROM NotificationRule r
            JOIN FETCH r.channel c
            WHERE r.isActive = true
              AND c.isActive = true
              AND r.eventType = :eventType
              AND (
                r.sourceType = 'ALL'
                OR (r.sourceType = :sourceType AND r.sourceId = :sourceId)
                OR (r.sourceType = 'OWNER' AND r.sourceId = :ownerId)
              )
            """)
    List<NotificationRule> findMatchingRules(
                                             @Param("eventType") NotificationEventType eventType,
                                             @Param("sourceType") SourceType sourceType,
                                             @Param("sourceId") UUID sourceId,
                                             @Param("ownerId") UUID ownerId);
}
