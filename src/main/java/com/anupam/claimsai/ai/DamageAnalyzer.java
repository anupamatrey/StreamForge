package com.anupam.claimsai.ai;

import java.util.List;

import com.anupam.claimsai.entity.ShotType;

public interface DamageAnalyzer extends AiComponent {

    List<DamageFindingResult> analyze(AiImage image, ShotType shotType);
}
