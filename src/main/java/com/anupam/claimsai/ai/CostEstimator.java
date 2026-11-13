package com.anupam.claimsai.ai;

import com.anupam.claimsai.entity.DamageType;
import com.anupam.claimsai.entity.Severity;

public interface CostEstimator {

    CostEstimate estimate(String part, DamageType damageType, Severity severity);
}
