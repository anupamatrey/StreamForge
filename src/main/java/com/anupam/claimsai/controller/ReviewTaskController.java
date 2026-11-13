package com.anupam.claimsai.controller;

import java.util.UUID;

import com.anupam.claimsai.dto.CompleteReviewTaskRequest;
import com.anupam.claimsai.dto.PageResponse;
import com.anupam.claimsai.dto.ReviewTaskResponse;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.service.ReviewService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/review-tasks")
public class ReviewTaskController {

    private static final Logger log = LoggerFactory.getLogger(ReviewTaskController.class);

    private final ReviewService reviewService;

    public ReviewTaskController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping
    public PageResponse<ReviewTaskResponse> list(
            @RequestParam(defaultValue = "OPEN") ReviewTaskStatus status,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return PageResponse.of(reviewService.listOpen(status, pageable), t -> t);
    }

    @PostMapping("/{id}/complete")
    public ReviewTaskResponse complete(@PathVariable UUID id,
                                       @RequestBody(required = false) CompleteReviewTaskRequest request) {
        log.info("Received review-task completion request for task {}", id);
        String assignedTo = request == null ? null : request.assignedTo();
        ReviewTaskResponse response = reviewService.completeTask(id, assignedTo);
        log.info("Completed review task {}", id);
        return response;
    }
}
