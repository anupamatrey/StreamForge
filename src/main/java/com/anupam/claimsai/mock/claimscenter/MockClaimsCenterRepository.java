package com.anupam.claimsai.mock.claimscenter;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MockClaimsCenterRepository extends JpaRepository<MockClaimsCenterClaim, UUID> {

    Optional<MockClaimsCenterClaim> findByExternalClaimReference(String externalClaimReference);

    Optional<MockClaimsCenterClaim> findByWorkbenchClaimId(UUID workbenchClaimId);

    Optional<MockClaimsCenterClaim> findTopByWorkbenchClaimIdOrderByReportVersionDesc(UUID workbenchClaimId);

    Optional<MockClaimsCenterClaim> findByIdempotencyKey(String idempotencyKey);

    Page<MockClaimsCenterClaim> findByWorkbenchClaimId(UUID workbenchClaimId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from MockClaimsCenterClaim c where c.externalClaimReference = :externalClaimReference")
    Optional<MockClaimsCenterClaim> findByExternalClaimReferenceForUpdate(
            @Param("externalClaimReference") String externalClaimReference);
}
