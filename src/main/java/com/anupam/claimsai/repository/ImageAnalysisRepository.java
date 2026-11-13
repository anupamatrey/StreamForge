package com.anupam.claimsai.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.entity.ImageAnalysis;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImageAnalysisRepository extends JpaRepository<ImageAnalysis, UUID> {

    List<ImageAnalysis> findByPerceptualHash(String perceptualHash);

    // ImageAnalysis.fileId is the primary key (@Id), so this looks up all analyses for a claim's image files.
    List<ImageAnalysis> findByFileIdIn(Collection<UUID> fileIds);
}
