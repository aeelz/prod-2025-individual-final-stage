package com.halcyon.platform.iam.domain.repository;

import com.halcyon.platform.iam.domain.model.InviteToken;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface InviteTokenRepository extends JpaRepository<InviteToken, UUID> {

    Optional<InviteToken> findByTokenHash(String tokenHash);

    Optional<InviteToken> findFirstByUserIdOrderByCreatedAtDesc(UUID userId);

    @Query(
            value = """
                    SELECT t FROM InviteToken t
                    JOIN FETCH t.user
                    LEFT JOIN FETCH t.issuedBy
                    LEFT JOIN FETCH t.revokedBy
                    WHERE (:status IS NULL)
                       OR (:status = 'USED'    AND t.status = 'USED')
                       OR (:status = 'REVOKED' AND t.status = 'REVOKED')
                       OR (:status = 'PENDING' AND t.status = 'PENDING' AND t.expiresAt > :now)
                       OR (:status = 'EXPIRED' AND (t.status = 'EXPIRED' OR (t.status = 'PENDING' AND t.expiresAt <= :now)))
                    """,
            countQuery = """
                    SELECT COUNT(t) FROM InviteToken t
                    WHERE (:status IS NULL)
                       OR (:status = 'USED'    AND t.status = 'USED')
                       OR (:status = 'REVOKED' AND t.status = 'REVOKED')
                       OR (:status = 'PENDING' AND t.status = 'PENDING' AND t.expiresAt > :now)
                       OR (:status = 'EXPIRED' AND (t.status = 'EXPIRED' OR (t.status = 'PENDING' AND t.expiresAt <= :now)))
                    """)
    Page<InviteToken> findByStatusFilter(
                                         @Param("status") String status,
                                         @Param("now") Instant now,
                                         Pageable pageable);

    @Modifying
    @Query("""
            UPDATE InviteToken t SET t.status = 'EXPIRED'
            WHERE t.status = 'PENDING' AND t.expiresAt <= :now
            """)
    int markExpired(@Param("now") Instant now);

    @EntityGraph(attributePaths = "user")
    List<InviteToken> findAllByUserIdOrderByCreatedAtDesc(UUID userId);
}
