package com.anupam.claimsai.repository;

import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.entity.DamageFinding;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DamageFindingRepository extends JpaRepository<DamageFinding, UUID> {

    List<DamageFinding> findByClaimId(UUID claimId);

    Page<DamageFinding> findByClaimId(UUID claimId, Pageable pageable);

    List<DamageFinding> findByFileId(UUID fileId);
}
