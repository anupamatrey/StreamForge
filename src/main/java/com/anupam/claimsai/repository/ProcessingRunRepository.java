package com.anupam.claimsai.repository;

import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.entity.ProcessingRun;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessingRunRepository extends JpaRepository<ProcessingRun, UUID> {

    List<ProcessingRun> findByClaimIdOrderByStartedAtAsc(UUID claimId);
}
