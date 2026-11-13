package com.anupam.claimsai.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anupam.claimsai.entity.DocumentExtraction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentExtractionRepository extends JpaRepository<DocumentExtraction, UUID> {

    Optional<DocumentExtraction> findByFileId(UUID fileId);

    @Query("select d from DocumentExtraction d where d.fileId in "
            + "(select f.id from ClaimFile f where f.claimId = :claimId)")
    List<DocumentExtraction> findByClaimId(@Param("claimId") UUID claimId);

    @Query(value = "select d from DocumentExtraction d where d.fileId in "
            + "(select f.id from ClaimFile f where f.claimId = :claimId)",
            countQuery = "select count(d) from DocumentExtraction d where d.fileId in "
                    + "(select f.id from ClaimFile f where f.claimId = :claimId)")
    Page<DocumentExtraction> findByClaimId(@Param("claimId") UUID claimId, Pageable pageable);
}
