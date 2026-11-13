package com.anupam.claimsai.ai;

import java.util.Map;

import com.anupam.claimsai.entity.DamageType;
import com.anupam.claimsai.entity.Severity;

/** bbox is normalized (0..1) with keys x, y, w, h. */
public record DamageFindingResult(String part, String zone, DamageType damageType, Severity severity,
                                  double confidence, Map<String, Object> bbox, String description,
                                  boolean preExistingSuspected) {
}
