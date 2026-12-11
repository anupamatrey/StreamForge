package com.anupam.claimsai.eligibility;

public enum BlockerCode {
    /** The workbench claim is not in the status the action requires. */
    CLAIM_STATUS,
    /** The report being sent is not the claim's current approved report. */
    REPORT_NOT_CURRENT,
    /** A file is still uploaded, queued or processing. */
    FILE_PROCESSING_PENDING,
    /** A file failed processing and has not been retried successfully. */
    FILE_PROCESSING_FAILED,
    /** A file needs review but has no review task that could resolve it. */
    FILE_NEEDS_REVIEW,
    /** A required adjuster review task (low confidence, validation, fraud, image quality) is not done. */
    OPEN_REVIEW_TASK,
    /** The claim was sent while reviews were unresolved and must be reconciled by an adjuster. */
    RECONCILIATION_REQUIRED;

    /** True for blockers caused by unresolved reviews or files, as opposed to workflow state. */
    public boolean isReviewBlocker() {
        return this != CLAIM_STATUS && this != REPORT_NOT_CURRENT;
    }
}
