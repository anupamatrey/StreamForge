package com.anupam.claimsai.repository;

import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.entity.AdjusterFeedback;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdjusterFeedbackRepository extends JpaRepository<AdjusterFeedback, UUID> {

    List<AdjusterFeedback> findByReportId(UUID reportId);
}
