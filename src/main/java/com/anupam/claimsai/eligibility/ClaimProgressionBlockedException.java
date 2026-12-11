package com.anupam.claimsai.eligibility;

import java.util.List;

import com.anupam.claimsai.exception.ConflictException;

/** HTTP 409: a claim cannot progress because of unresolved reviews or its workflow state. */
public class ClaimProgressionBlockedException extends ConflictException {

    private final transient EligibilityResult result;

    public ClaimProgressionBlockedException(EligibilityResult result) {
        super(result.message());
        this.result = result;
    }

    public EligibilityResult result() {
        return result;
    }

    public List<String> details() {
        return result.details();
    }
}
