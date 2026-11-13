package com.anupam.claimsai.controller;

import java.util.UUID;

import com.anupam.claimsai.dto.ReviewActionRequest;
import com.anupam.claimsai.service.ReviewService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ReviewController {

    private static final Logger log = LoggerFactory.getLogger(ReviewController.class);

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @PostMapping("/findings/{id}/review")
    public ResponseEntity<Void> reviewFinding(@PathVariable UUID id, @Valid @RequestBody ReviewActionRequest request) {
        log.info("Received finding review for {} with action {} (correctionProvided={}, commentProvided={})",
                id, request.action(), request.correctedValue() != null, request.comment() != null);
        reviewService.reviewFinding(id, request);
        log.info("Saved finding review for {}", id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/fields/{id}/review")
    public ResponseEntity<Void> reviewField(@PathVariable UUID id, @Valid @RequestBody ReviewActionRequest request) {
        log.info("Received field review for {} with action {} (correctionProvided={}, commentProvided={})",
                id, request.action(), request.correctedValue() != null, request.comment() != null);
        reviewService.reviewField(id, request);
        log.info("Saved field review for {}", id);
        return ResponseEntity.noContent().build();
    }
}
