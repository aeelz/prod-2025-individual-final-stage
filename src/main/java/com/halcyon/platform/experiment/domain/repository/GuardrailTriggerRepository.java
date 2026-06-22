package com.halcyon.platform.experiment.domain.repository;

import com.halcyon.platform.experiment.domain.model.GuardrailTrigger;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GuardrailTriggerRepository extends JpaRepository<GuardrailTrigger, UUID> {

    List<GuardrailTrigger> findByExperimentIdOrderByTriggeredAtDesc(UUID experimentId);

    void deleteByExperimentId(UUID experimentId);
}
