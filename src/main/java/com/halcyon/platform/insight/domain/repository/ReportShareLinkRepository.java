package com.halcyon.platform.insight.domain.repository;

import com.halcyon.platform.insight.domain.model.ReportShareLink;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportShareLinkRepository extends JpaRepository<ReportShareLink, UUID> {

    Optional<ReportShareLink> findByToken(UUID token);
}
