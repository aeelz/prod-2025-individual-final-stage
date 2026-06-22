package com.halcyon.platform.decide.domain.repository;

import com.halcyon.platform.decide.domain.model.SubjectParticipation;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface SubjectParticipationRepository extends
        JpaRepository<SubjectParticipation, SubjectParticipation.SubjectParticipationId> {

    @Query("""
            SELECT sp FROM SubjectParticipation sp
            WHERE sp.subjectId = :subjectId
            AND sp.experimentId = :experimentId
            """)
    SubjectParticipation findBySubjectIdAndExperimentId(
                                                        @Param("subjectId") String subjectId,
                                                        @Param("experimentId") UUID experimentId);

    @Query(value = """
            SELECT sp.experiment_id FROM subject_participations sp
            JOIN experiments e ON sp.experiment_id = e.id
            WHERE sp.subject_id = :subjectId
              AND sp.released_at IS NULL
              AND EXISTS (
                  SELECT 1 FROM jsonb_array_elements_text(e.conflict_domains) AS d
                  WHERE d = ANY(:domains)
              )
            LIMIT 1
            """, nativeQuery = true)
    UUID findActiveExperimentIdInAnyDomain(
                                           @Param("subjectId") String subjectId,
                                           @Param("domains") String[] domains);

    @Query("""
            SELECT COUNT(sp) FROM SubjectParticipation sp
            WHERE sp.subjectId = :subjectId
            AND sp.releasedAt IS NULL
            """)
    int countActiveBySubjectId(@Param("subjectId") String subjectId);

    @Query("""
            SELECT MAX(sp.releasedAt) FROM SubjectParticipation sp
            WHERE sp.subjectId = :subjectId
            AND sp.releasedAt IS NOT NULL
            """)
    Instant findReleaseTime(@Param("subjectId") String subjectId);

    boolean existsBySubjectIdAndExperimentId(String subjectId, UUID experimentId);

    @Modifying
    @Query("""
            UPDATE SubjectParticipation sp
            SET sp.releasedAt = :releasedAt
            WHERE sp.experimentId = :experimentId
            AND sp.releasedAt IS NULL
            """)
    void releaseByExperimentId(
                               @Param("experimentId") UUID experimentId,
                               @Param("releasedAt") Instant releasedAt);
}
