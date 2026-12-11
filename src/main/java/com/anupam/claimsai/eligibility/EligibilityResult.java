package com.anupam.claimsai.eligibility;

import java.util.List;
import java.util.UUID;

public record EligibilityResult(UUID claimId, String claimNumber, ClaimAction action, List<Blocker> blockers) {

    public EligibilityResult {
        blockers = List.copyOf(blockers);
    }

    public boolean eligible() {
        return blockers.isEmpty();
    }

    public boolean has(BlockerCode code) {
        return blockers.stream().anyMatch(b -> b.code() == code);
    }

    /** True when unresolved reviews/files (not just workflow state) block the claim. */
    public boolean hasReviewBlockers() {
        return blockers.stream().anyMatch(b -> b.code().isReviewBlocker());
    }

    public List<String> details() {
        return blockers.stream().map(Blocker::describe).toList();
    }

    public String message() {
        String claim = claimNumber == null ? String.valueOf(claimId) : claimNumber;
        return "Cannot " + action.description() + " for claim " + claim + ": resolve " + blockers.size()
                + " blocking issue(s) listed in details";
    }
}
