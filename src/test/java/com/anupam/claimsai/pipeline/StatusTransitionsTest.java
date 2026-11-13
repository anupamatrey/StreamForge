package com.anupam.claimsai.pipeline;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.exception.InvalidStatusTransitionException;
import org.junit.jupiter.api.Test;

class StatusTransitionsTest {

    @Test
    void fileHappyPath() {
        assertTrue(FileStatusTransitions.canTransition(FileStatus.UPLOADED, FileStatus.QUEUED));
        assertTrue(FileStatusTransitions.canTransition(FileStatus.QUEUED, FileStatus.PROCESSING));
        assertTrue(FileStatusTransitions.canTransition(FileStatus.PROCESSING, FileStatus.PROCESSED));
        assertTrue(FileStatusTransitions.canTransition(FileStatus.PROCESSING, FileStatus.NEEDS_REVIEW));
        assertTrue(FileStatusTransitions.canTransition(FileStatus.PROCESSING, FileStatus.REJECTED));
    }

    @Test
    void fileIllegalMoves() {
        assertFalse(FileStatusTransitions.canTransition(FileStatus.UPLOADED, FileStatus.PROCESSED));
        assertFalse(FileStatusTransitions.canTransition(FileStatus.REJECTED, FileStatus.QUEUED));
        assertFalse(FileStatusTransitions.canTransition(FileStatus.PROCESSED, FileStatus.PROCESSING));
        assertThrows(InvalidStatusTransitionException.class,
                () -> FileStatusTransitions.assertAllowed(FileStatus.REJECTED, FileStatus.PROCESSED));
    }

    @Test
    void failedFilesCanBeRetried() {
        assertDoesNotThrow(() -> FileStatusTransitions.assertAllowed(FileStatus.FAILED, FileStatus.QUEUED));
    }

    @Test
    void claimTransitions() {
        assertTrue(ClaimStatusTransitions.canTransition(ClaimStatus.OPEN, ClaimStatus.PROCESSING));
        assertTrue(ClaimStatusTransitions.canTransition(ClaimStatus.PROCESSING, ClaimStatus.PENDING_REVIEW));
        assertTrue(ClaimStatusTransitions.canTransition(ClaimStatus.PENDING_REVIEW, ClaimStatus.REPORT_READY));
        assertTrue(ClaimStatusTransitions.canTransition(ClaimStatus.REPORT_READY, ClaimStatus.SENT_TO_CLAIM_SYSTEM));
        assertFalse(ClaimStatusTransitions.canTransition(ClaimStatus.CLOSED, ClaimStatus.PROCESSING));
        assertFalse(ClaimStatusTransitions.canTransition(ClaimStatus.OPEN, ClaimStatus.REPORT_READY));
        assertThrows(InvalidStatusTransitionException.class,
                () -> ClaimStatusTransitions.assertAllowed(ClaimStatus.CLOSED, ClaimStatus.OPEN));
    }

    @Test
    void everyStatusHasADefinedTransitionSet() {
        for (FileStatus s : FileStatus.values()) {
            assertDoesNotThrow(() -> FileStatusTransitions.canTransition(s, s));
        }
        for (ClaimStatus s : ClaimStatus.values()) {
            assertDoesNotThrow(() -> ClaimStatusTransitions.canTransition(s, s));
        }
    }
}
