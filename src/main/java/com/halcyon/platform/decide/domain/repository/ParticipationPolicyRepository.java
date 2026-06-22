package com.halcyon.platform.decide.domain.repository;

import com.halcyon.platform.decide.domain.model.ParticipationPolicy;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ParticipationPolicyRepository extends JpaRepository<ParticipationPolicy, UUID> {

    Optional<ParticipationPolicy> findByIsGlobalTrue();
}
