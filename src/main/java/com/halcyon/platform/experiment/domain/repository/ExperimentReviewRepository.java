package com.halcyon.platform.experiment.domain.repository;

import com.halcyon.platform.experiment.domain.model.ExperimentReview;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ExperimentReviewRepository extends JpaRepository<ExperimentReview, UUID> {

    long countByExperimentIdAndDecisionAndExperimentVersion(
                                                            UUID experimentId,
                                                            ExperimentReview.Decision decision,
                                                            Integer experimentVersion);

    boolean existsByExperimentIdAndReviewerIdAndExperimentVersion(
                                                                  UUID experimentId,
                                                                  UUID reviewerId,
                                                                  Integer experimentVersion);

    void deleteAllByExperimentId(UUID experimentId);
}
