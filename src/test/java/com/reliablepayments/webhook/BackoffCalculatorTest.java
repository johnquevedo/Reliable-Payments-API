package com.reliablepayments.webhook;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BackoffCalculatorTest {

    @Test
    void exponentialGrowthWithEqualJitterBounds() {
        // base=10, attempt 1 -> target 10, half 5, range [5, 10]
        assertThat(BackoffCalculator.computeDelaySeconds(10, 3600, 1, 0.0)).isEqualTo(5);
        assertThat(BackoffCalculator.computeDelaySeconds(10, 3600, 1, 1.0)).isEqualTo(10);
        // attempt 2 -> target 20, half 10, range [10, 20]
        assertThat(BackoffCalculator.computeDelaySeconds(10, 3600, 2, 0.0)).isEqualTo(10);
        assertThat(BackoffCalculator.computeDelaySeconds(10, 3600, 2, 1.0)).isEqualTo(20);
        // attempt 3 -> target 40, half 20
        assertThat(BackoffCalculator.computeDelaySeconds(10, 3600, 3, 0.0)).isEqualTo(20);
    }

    @Test
    void respectsMaximumCap() {
        // base=10, attempt 20 would be enormous; capped at 100 -> half 50
        assertThat(BackoffCalculator.computeDelaySeconds(10, 100, 20, 0.0)).isEqualTo(50);
        assertThat(BackoffCalculator.computeDelaySeconds(10, 100, 20, 1.0)).isEqualTo(100);
    }

    @Test
    void zeroBaseYieldsImmediateRetry() {
        assertThat(BackoffCalculator.computeDelaySeconds(0, 3600, 1, 0.5)).isZero();
        assertThat(BackoffCalculator.computeDelaySeconds(0, 3600, 5, 1.0)).isZero();
    }
}
