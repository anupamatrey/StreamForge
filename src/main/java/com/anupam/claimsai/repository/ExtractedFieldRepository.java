package com.anupam.claimsai.repository;

import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.entity.ExtractedField;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExtractedFieldRepository extends JpaRepository<ExtractedField, UUID> {

    List<ExtractedField> findByDocumentId(UUID documentId);

    @Query("select ef from ExtractedField ef where ef.documentId in "
            + "(select d.id from DocumentExtraction d where d.fileId in "
            + "(select f.id from ClaimFile f where f.claimId = :claimId))")
    List<ExtractedField> findByClaimId(@Param("claimId") UUID claimId);
}
