package com.anupam.claimsai.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anupam.claimsai.entity.ClaimReport;
import com.anupam.claimsai.entity.ReportStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClaimReportRepository extends JpaRepository<ClaimReport, UUID> {

    @Query("select r.claimId from ClaimReport r where r.id = :id")
    Optional<UUID> findClaimIdById(@Param("id") UUID id);

    Page<ClaimReport> findByClaimIdOrderByVersionDesc(UUID claimId, Pageable pageable);

    Optional<ClaimReport> findTopByClaimIdOrderByVersionDesc(UUID claimId);

    List<ClaimReport> findByClaimIdAndStatusNot(UUID claimId, ReportStatus status);
}
