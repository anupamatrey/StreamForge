package com.anupam.claimsai.pipeline;

import static com.anupam.claimsai.entity.FileStatus.FAILED;
import static com.anupam.claimsai.entity.FileStatus.NEEDS_REVIEW;
import static com.anupam.claimsai.entity.FileStatus.PROCESSED;
import static com.anupam.claimsai.entity.FileStatus.PROCESSING;
import static com.anupam.claimsai.entity.FileStatus.QUEUED;
import static com.anupam.claimsai.entity.FileStatus.REJECTED;
import static com.anupam.claimsai.entity.FileStatus.UPLOADED;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.exception.InvalidStatusTransitionException;

public final class FileStatusTransitions {

    private static final Map<FileStatus, Set<FileStatus>> ALLOWED = new EnumMap<>(FileStatus.class);

    static {
        ALLOWED.put(UPLOADED, Set.of(QUEUED, REJECTED));
        ALLOWED.put(QUEUED, Set.of(PROCESSING, FAILED));
        ALLOWED.put(PROCESSING, Set.of(PROCESSED, NEEDS_REVIEW, REJECTED, FAILED));
        ALLOWED.put(NEEDS_REVIEW, Set.of(QUEUED, PROCESSED));
        ALLOWED.put(PROCESSED, Set.of(QUEUED));
        ALLOWED.put(FAILED, Set.of(QUEUED));
        ALLOWED.put(REJECTED, Set.of());
    }

    private FileStatusTransitions() {
    }

    public static boolean canTransition(FileStatus from, FileStatus to) {
        return ALLOWED.get(from).contains(to);
    }

    public static void assertAllowed(FileStatus from, FileStatus to) {
        if (!canTransition(from, to)) {
            throw new InvalidStatusTransitionException("file", from, to);
        }
    }
}
