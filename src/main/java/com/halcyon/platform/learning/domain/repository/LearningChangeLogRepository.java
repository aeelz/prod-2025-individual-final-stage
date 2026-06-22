package com.halcyon.platform.learning.domain.repository;

import com.halcyon.platform.learning.domain.model.LearningChangeLog;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LearningChangeLogRepository extends JpaRepository<LearningChangeLog, UUID> {

    List<LearningChangeLog> findByLearningIdOrderByChangedAtDesc(UUID learningId);
}
