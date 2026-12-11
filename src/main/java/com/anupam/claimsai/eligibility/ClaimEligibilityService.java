package com.anupam.claimsai.eligibility;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.ClaimReport;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.entity.ReportStatus;
import com.anupam.claimsai.entity.ReviewTask;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.ClaimReportRepository;
import com.anupam.claimsai.repository.ClaimRepository;
import com.anupam.claimsai.repository.ReviewTaskRepository;
import com.anupam.claimsai.service.ReviewTaskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Single source of truth for whether a claim may progress (report approval, claim-system push, settlement
 * approval, payment initiation). Every manual endpoint, scheduled job and event consumer goes through here.
 *
 * <p>Blocking: open (non-DONE) review tasks other than REPORT_APPROVAL, files still pending or FAILED, and
 * NEEDS_REVIEW files without any review task. Not blocking: DONE tasks (adjuster-resolved, or technical failures
 * closed by a successful reprocess), FAILED processing runs, superseded reports, REJECTED files (excluded from
 * analysis; customer must re-upload) and the extraction's historical validation status.
 *
 * <p>Methods are not transactional on purpose: callers run inside their own transaction and lock the claim row
 * ({@code SELECT ... FOR UPDATE}) so the check and the state change it guards are atomic with respect to review
 * task creation and other progression attempts.
 */
@Service
public class ClaimEligibilityService {

    private static final Logger log = LoggerFactory.getLogger(ClaimEligibilityService.class);
    private static final Set<FileStatus> PENDING_FILES = EnumSet.of(FileStatus.UPLOADED, FileStatus.QUEUED,
            FileStatus.PROCESSING);

    private final ClaimRepository claims;
    private final ClaimFileRepository files;
    private final ReviewTaskRepository tasks;
    private final ClaimReportRepository reports;
    private final ReviewTaskService reviewTasks;

    public ClaimEligibilityService(ClaimRepository claims, ClaimFileRepository files, ReviewTaskRepository tasks,
                                   ClaimReportRepository reports, ReviewTaskService reviewTasks) {
        this.claims = claims;
        this.files = files;
        this.tasks = tasks;
        this.reports = reports;
        this.reviewTasks = reviewTasks;
    }

    /** Locks the claim row, then throws {@link ClaimProgressionBlockedException} (409) when the action is blocked. */
    public Claim requireEligible(UUID claimId, ClaimAction action) {
        Claim claim = lock(claimId);
        requireEligible(claim, action, null);
        return claim;
    }

    /**
     * Throws when {@code lockedClaim} (already locked by the caller) cannot take {@code action}. For steps after the
     * claim was sent, a blocked claim is flagged for reconciliation; callers that must keep that flag declare
     * {@code noRollbackFor = ClaimProgressionBlockedException.class}.
     */
    public void requireEligible(Claim lockedClaim, ClaimAction action, UUID reportId) {
        EligibilityResult result = evaluate(lockedClaim, action, reportId);
        if (result.eligible()) {
            return;
        }
        log.warn("Claim {} blocked from {}: {}", lockedClaim.getId(), action, result.details());
        if (action.afterSend()) {
            flagForReconciliation(lockedClaim, result);
        }
        throw new ClaimProgressionBlockedException(result);
    }

    public Claim lock(UUID claimId) {
        return claims.findByIdForUpdate(claimId)
                .orElseThrow(() -> new NotFoundException("Claim not found: " + claimId));
    }

    /** Pure evaluation; {@code reportId} is only used by {@link ClaimAction#SEND_TO_CLAIM_SYSTEM}. */
    public EligibilityResult evaluate(Claim claim, ClaimAction action, UUID reportId) {
        List<Blocker> blockers = new ArrayList<>();
        if (claim.getStatus() != action.requiredStatus()) {
            blockers.add(new Blocker(BlockerCode.CLAIM_STATUS, "Claim is " + claim.getStatus() + "; "
                    + action.description() + " requires " + action.requiredStatus(), null, null));
        }
        if (action == ClaimAction.SEND_TO_CLAIM_SYSTEM) {
            reportBlocker(claim.getId(), reportId).ifPresent(blockers::add);
        }
        blockers.addAll(reviewBlockers(claim.getId()));
        return new EligibilityResult(claim.getId(), claim.getClaimNumber(), action, blockers);
    }

    /** Unresolved reviews and files only (ignores workflow status). */
    public List<Blocker> reviewBlockers(UUID claimId) {
        List<ClaimFile> claimFiles = files.findByClaimId(claimId);
        Map<UUID, ClaimFile> filesById = claimFiles.stream()
                .collect(Collectors.toMap(ClaimFile::getId, Function.identity()));
        List<ReviewTask> claimTasks = tasks.findByClaimId(claimId);
        Set<UUID> filesWithTasks = claimTasks.stream().map(ReviewTask::getFileId)
                .filter(id -> id != null).collect(Collectors.toSet());

        List<Blocker> blockers = new ArrayList<>();
        for (ClaimFile file : claimFiles) {
            if (PENDING_FILES.contains(file.getStatus())) {
                blockers.add(new Blocker(BlockerCode.FILE_PROCESSING_PENDING, "File '" + file.getOriginalFilename()
                        + "' is " + file.getStatus() + "; wait for processing to finish", file.getId(), null));
            } else if (file.getStatus() == FileStatus.FAILED) {
                blockers.add(new Blocker(BlockerCode.FILE_PROCESSING_FAILED, "File '" + file.getOriginalFilename()
                        + "' failed processing (" + nullToDash(file.getRejectionReason())
                        + "); retry it with POST /api/v1/files/" + file.getId() + "/retry", file.getId(), null));
            } else if (file.getStatus() == FileStatus.NEEDS_REVIEW && !filesWithTasks.contains(file.getId())) {
                blockers.add(new Blocker(BlockerCode.FILE_NEEDS_REVIEW, "File '" + file.getOriginalFilename()
                        + "' needs review (" + nullToDash(file.getRejectionReason())
                        + ") but has no review task; reprocess the file or contact support", file.getId(), null));
            }
        }
        for (ReviewTask task : claimTasks) {
            if (task.getStatus() == ReviewTaskStatus.DONE || task.getTaskType() == ReviewTaskType.REPORT_APPROVAL) {
                continue;
            }
            blockers.add(taskBlocker(task, filesById.get(task.getFileId())));
        }
        return blockers;
    }

    /**
     * Flags a sent claim whose reviews are unresolved with a RECONCILIATION review task (at most one open), so an
     * adjuster verifies the external record. Never cancels payments, changes paid claims or rewrites history.
     */
    public void flagForReconciliation(Claim claim, EligibilityResult result) {
        if (claim.getStatus() != ClaimStatus.SENT_TO_CLAIM_SYSTEM) {
            return;
        }
        boolean unresolvedReviews = result.blockers().stream()
                .anyMatch(b -> b.code().isReviewBlocker() && b.code() != BlockerCode.RECONCILIATION_REQUIRED);
        if (!unresolvedReviews) {
            return;
        }
        if (reviewTasks.flagForReconciliation(claim.getId(), "Claim was sent to the claim system while adjuster "
                + "reviews were unresolved; " + result.action().description()
                + " is blocked. Resolve the open reviews, verify the external claim record, then complete this task")) {
            log.warn("Claim {} flagged for reconciliation ({} blocked)", claim.getId(), result.action());
        }
    }

    private java.util.Optional<Blocker> reportBlocker(UUID claimId, UUID reportId) {
        ClaimReport latest = reports.findTopByClaimIdOrderByVersionDesc(claimId).orElse(null);
        if (reportId == null || latest == null || !latest.getId().equals(reportId)) {
            return java.util.Optional.of(new Blocker(BlockerCode.REPORT_NOT_CURRENT, "Report " + reportId
                    + " is not the claim's current report"
                    + (latest == null ? "" : " (current is v" + latest.getVersion() + ")"), null, null));
        }
        if (latest.getStatus() != ReportStatus.APPROVED) {
            return java.util.Optional.of(new Blocker(BlockerCode.REPORT_NOT_CURRENT, "Report v"
                    + latest.getVersion() + " is " + latest.getStatus() + ", not APPROVED", null, null));
        }
        return java.util.Optional.empty();
    }

    private static Blocker taskBlocker(ReviewTask task, ClaimFile file) {
        String complete = "POST /api/v1/review-tasks/" + task.getId() + "/complete";
        if (task.getTaskType() == ReviewTaskType.RECONCILIATION) {
            return new Blocker(BlockerCode.RECONCILIATION_REQUIRED, nullToDash(task.getReason()) + " (" + complete
                    + ")", null, task.getId());
        }
        String subject = file == null ? "claim" : "file '" + file.getOriginalFilename() + "'";
        return new Blocker(BlockerCode.OPEN_REVIEW_TASK, task.getTaskType() + " review for " + subject + " is "
                + task.getStatus() + ": " + nullToDash(task.getReason()) + ". Resolve it, then " + complete,
                task.getFileId(), task.getId());
    }

    private static String nullToDash(String s) {
        return s == null || s.isBlank() ? "-" : s;
    }
}
