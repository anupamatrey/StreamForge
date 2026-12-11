package com.anupam.claimsai.repository;

import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.entity.ReviewTask;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.entity.ReviewTaskType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewTaskRepository extends JpaRepository<ReviewTask, UUID> {

    Page<ReviewTask> findByStatus(ReviewTaskStatus status, Pageable pageable);

    boolean existsByClaimIdAndTaskTypeAndStatusNot(UUID claimId, ReviewTaskType taskType, ReviewTaskStatus status);

    List<ReviewTask> findByClaimIdAndTaskTypeAndStatusNot(UUID claimId, ReviewTaskType taskType,
                                                          ReviewTaskStatus status);

    List<ReviewTask> findByFileIdAndStatusNot(UUID fileId, ReviewTaskStatus status);

    List<ReviewTask> findByClaimId(UUID claimId);
}
