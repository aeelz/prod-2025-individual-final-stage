package com.halcyon.platform.experiment.domain.repository;

import com.halcyon.platform.experiment.domain.model.ApproverGroup;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ApproverGroupRepository extends JpaRepository<ApproverGroup, UUID> {

    Optional<ApproverGroup> findByExperimenterId(UUID experimenterId);
}
