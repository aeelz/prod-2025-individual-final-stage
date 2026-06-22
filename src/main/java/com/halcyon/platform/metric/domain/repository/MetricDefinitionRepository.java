package com.halcyon.platform.metric.domain.repository;

import com.halcyon.platform.metric.domain.model.MetricDefinition;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MetricDefinitionRepository extends JpaRepository<MetricDefinition, UUID> {

    Optional<MetricDefinition> findByMetricKey(String metricKey);

    boolean existsByMetricKey(String metricKey);
}
