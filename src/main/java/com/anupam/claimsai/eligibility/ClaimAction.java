package com.anupam.claimsai.eligibility;

import com.anupam.claimsai.entity.ClaimStatus;

/** Claim progression steps that require every blocking adjuster review to be resolved first. */
public enum ClaimAction {
    APPROVE_REPORT("approve the report", ClaimStatus.PENDING_REVIEW, false),
    SEND_TO_CLAIM_SYSTEM("send the claim to the claim system", ClaimStatus.REPORT_READY, false),
    APPROVE_SETTLEMENT("approve the settlement", ClaimStatus.SENT_TO_CLAIM_SYSTEM, true),
    INITIATE_PAYMENT("initiate payment", ClaimStatus.SENT_TO_CLAIM_SYSTEM, true);

    private final String description;
    private final ClaimStatus requiredStatus;
    private final boolean afterSend;

    ClaimAction(String description, ClaimStatus requiredStatus, boolean afterSend) {
        this.description = description;
        this.requiredStatus = requiredStatus;
        this.afterSend = afterSend;
    }

    public String description() {
        return description;
    }

    /** Workbench claim status the action requires. */
    public ClaimStatus requiredStatus() {
        return requiredStatus;
    }

    /** True for steps that happen after the claim was sent; blocked claims are flagged for reconciliation. */
    public boolean afterSend() {
        return afterSend;
    }
}
