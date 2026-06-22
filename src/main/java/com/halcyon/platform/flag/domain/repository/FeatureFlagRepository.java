package com.halcyon.platform.flag.domain.repository;

import com.halcyon.platform.flag.domain.model.FeatureFlag;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface FeatureFlagRepository extends JpaRepository<FeatureFlag, UUID> {

    Optional<FeatureFlag> findByKey(String flagKey);

    boolean existsByKey(String flagKey);

    @Query("""
            SELECT f FROM FeatureFlag f
            WHERE :search IS NULL
               OR f.key ILIKE CAST(:search AS string)
               OR f.description ILIKE CAST(:search AS string)
            ORDER BY f.createdAt DESC
            """)
    Page<FeatureFlag> findAllWithSearch(@Param("search") String search, Pageable pageable);
}
