package com.anupam.claimsai.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.FileStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClaimFileRepository extends JpaRepository<ClaimFile, UUID> {

    @Query("select f.claimId from ClaimFile f where f.id = :id")
    Optional<UUID> findClaimIdById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from ClaimFile f where f.id = :id")
    Optional<ClaimFile> findByIdForUpdate(@Param("id") UUID id);

    List<ClaimFile> findByClaimId(UUID claimId);

    Page<ClaimFile> findByClaimId(UUID claimId, Pageable pageable);

    Optional<ClaimFile> findByClaimIdAndSha256(UUID claimId, String sha256);

    boolean existsByClaimIdAndSha256(UUID claimId, String sha256);

    long countByClaimIdAndStatusIn(UUID claimId, Collection<FileStatus> statuses);

    long countByClaimId(UUID claimId);
}
