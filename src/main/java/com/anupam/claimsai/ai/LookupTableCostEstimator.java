package com.anupam.claimsai.ai;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;

import com.anupam.claimsai.entity.DamageType;
import com.anupam.claimsai.entity.Severity;
import org.springframework.stereotype.Component;

/** Simple lookup-table estimator: base part cost x severity factor x damage-type factor, as a +/-15% range. */
@Component
public class LookupTableCostEstimator implements CostEstimator {

    private static final String CURRENCY = "USD";
    private static final double DEFAULT_BASE = 500;

    private static final Map<String, Double> PART_BASE = Map.ofEntries(
            Map.entry("front_bumper", 600d), Map.entry("rear_bumper", 550d), Map.entry("hood", 800d),
            Map.entry("trunk", 700d), Map.entry("left_door", 900d), Map.entry("right_door", 900d),
            Map.entry("left_fender", 500d), Map.entry("right_fender", 500d), Map.entry("roof", 1200d),
            Map.entry("windshield", 450d), Map.entry("left_headlight", 350d), Map.entry("right_headlight", 350d),
            Map.entry("left_taillight", 250d), Map.entry("right_taillight", 250d), Map.entry("wheel", 400d),
            Map.entry("side_mirror", 200d));

    private static final Map<Severity, Double> SEVERITY_FACTOR = Map.of(
            Severity.MINOR, 0.3, Severity.MODERATE, 0.7, Severity.SEVERE, 1.5, Severity.TOTAL, 3.0);

    private static final Map<DamageType, Double> TYPE_FACTOR = Map.of(
            DamageType.SCRATCH, 0.5, DamageType.PAINT_DAMAGE, 0.5, DamageType.DENT, 0.8, DamageType.CRACK, 0.9);

    @Override
    public CostEstimate estimate(String part, DamageType damageType, Severity severity) {
        String key = part == null ? "" : part.strip().toLowerCase(Locale.ROOT).replace(' ', '_');
        double base = PART_BASE.getOrDefault(key, DEFAULT_BASE);
        double mid = base * SEVERITY_FACTOR.getOrDefault(severity, 1.0) * TYPE_FACTOR.getOrDefault(damageType, 1.0);
        return new CostEstimate(money(mid * 0.85), money(mid * 1.15), CURRENCY);
    }

    private static BigDecimal money(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}
