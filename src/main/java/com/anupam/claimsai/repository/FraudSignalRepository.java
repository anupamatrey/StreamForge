package com.anupam.claimsai.repository;

import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.entity.FraudSignal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FraudSignalRepository extends JpaRepository<FraudSignal, UUID> {

    List<FraudSignal> findByClaimId(UUID claimId);

    Page<FraudSignal> findByClaimId(UUID claimId, Pageable pageable);

    void deleteByClaimId(UUID claimId);
}
