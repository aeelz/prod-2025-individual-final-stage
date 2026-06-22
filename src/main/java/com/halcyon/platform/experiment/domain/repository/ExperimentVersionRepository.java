package com.halcyon.platform.experiment.domain.repository;

import com.halcyon.platform.experiment.domain.model.ExperimentVersion;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ExperimentVersionRepository extends JpaRepository<ExperimentVersion, UUID> {

    List<ExperimentVersion> findByExperimentIdOrderByVersionAsc(UUID experimentId);

    void deleteByExperimentId(UUID experimentId);
}
