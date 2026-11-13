package com.anupam.claimsai.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import com.anupam.claimsai.entity.DamageType;
import com.anupam.claimsai.entity.Severity;
import org.junit.jupiter.api.Test;

class LookupTableCostEstimatorTest {

    private final CostEstimator estimator = new LookupTableCostEstimator();

    @Test
    void severityRaisesTheEstimate() {
        CostEstimate minor = estimator.estimate("front_bumper", DamageType.DENT, Severity.MINOR);
        CostEstimate severe = estimator.estimate("front_bumper", DamageType.DENT, Severity.SEVERE);
        assertThat(severe.low()).isGreaterThan(minor.high());
        assertThat(minor.low()).isLessThan(minor.high());
        assertThat(minor.currency()).isEqualTo("USD");
    }

    @Test
    void knownPartUsesTableAndUnknownPartUsesDefault() {
        CostEstimate known = estimator.estimate("Front Bumper", DamageType.OTHER, Severity.MODERATE);
        assertThat(known.low()).isEqualByComparingTo(new BigDecimal("357.00"));
        CostEstimate unknown = estimator.estimate("mystery_part", DamageType.OTHER, Severity.MODERATE);
        assertThat(unknown.low()).isEqualByComparingTo(new BigDecimal("297.50"));
    }
}
