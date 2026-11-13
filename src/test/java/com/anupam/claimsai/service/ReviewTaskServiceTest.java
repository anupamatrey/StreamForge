package com.anupam.claimsai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.entity.ReviewTask;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.repository.ReviewTaskRepository;
import org.junit.jupiter.api.Test;

class ReviewTaskServiceTest {
    @Test
    void completesOnlyTechnicalFailureTasks() {
        ReviewTaskRepository tasks = mock(ReviewTaskRepository.class);
        ReviewTask technical = task("Field extraction failed", ReviewTaskType.LOW_CONFIDENCE);
        ReviewTask validation = task("Invalid VIN", ReviewTaskType.VALIDATION_FAILED);
        ReviewTask lowConfidence = task("Low confidence fields: vin", ReviewTaskType.LOW_CONFIDENCE);
        UUID fileId = UUID.randomUUID();
        when(tasks.findByFileIdAndStatusNot(fileId, ReviewTaskStatus.DONE))
                .thenReturn(List.of(technical, validation, lowConfidence));

        new ReviewTaskService(tasks).completePreviousTechnicalFailures(fileId);

        assertEquals(ReviewTaskStatus.DONE, technical.getStatus());
        assertNotNull(technical.getCompletedAt());
        assertEquals(ReviewTaskStatus.OPEN, validation.getStatus());
        assertEquals(ReviewTaskStatus.OPEN, lowConfidence.getStatus());
        verify(tasks).save(technical);
        verify(tasks).findByFileIdAndStatusNot(fileId, ReviewTaskStatus.DONE);
        verifyNoMoreInteractions(tasks);
    }

    private ReviewTask task(String reason, ReviewTaskType type) {
        ReviewTask task = new ReviewTask();
        task.setReason(reason);
        task.setTaskType(type);
        return task;
    }
}
