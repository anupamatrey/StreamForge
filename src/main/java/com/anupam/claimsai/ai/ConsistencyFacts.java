package com.anupam.claimsai.ai;

import java.util.List;

/** Structured facts handed to {@link ConsistencyChecker}; strings are already clipped/trusted-wrapped by the caller. */
public record ConsistencyFacts(String lossDescription, String vehicleSummary, List<String> damageSummary,
                               List<String> documentFieldsSummary) {
}
