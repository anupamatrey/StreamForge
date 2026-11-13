package com.anupam.claimsai.repository;

import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.entity.ClaimVehicle;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClaimVehicleRepository extends JpaRepository<ClaimVehicle, UUID> {

    List<ClaimVehicle> findByClaimId(UUID claimId);
}
