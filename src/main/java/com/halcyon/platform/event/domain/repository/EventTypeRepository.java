package com.halcyon.platform.event.domain.repository;

import com.halcyon.platform.event.domain.model.EventType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface EventTypeRepository extends JpaRepository<EventType, UUID> {

    Optional<EventType> findByEventKey(String eventKey);

    boolean existsByEventKey(String eventKey);
}
