package com.campusfix.strategy;

import static com.campusfix.support.TestRequests.request;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.campusfix.enums.PriorityLevel;
import com.campusfix.enums.Severity;

class EmergencyPriorityStrategyTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");

    private final EmergencyPriorityStrategy strategy = new EmergencyPriorityStrategy();

    @Test
    void emergenciesAreAlwaysCritical() {
        PriorityResult result = strategy.calculate(request(Severity.LOW, 1, "ELECTRICAL", NOW), NOW);

        assertThat(result.level()).isEqualTo(PriorityLevel.CRITICAL);
    }

    @Test
    void emergencyScoreAlwaysStartsAboveTheNormalRange() {
        PriorityResult result = strategy.calculate(request(Severity.LOW, 1, "ELECTRICAL", NOW), NOW);

        assertThat(result.score()).isEqualTo(108);
    }

    @Test
    void largerEmergenciesRankAboveSmallerOnes() {
        PriorityResult small = strategy.calculate(request(Severity.CRITICAL, 2, "PLUMBING", NOW), NOW);
        PriorityResult large = strategy.calculate(request(Severity.CRITICAL, 80, "PLUMBING", NOW), NOW);

        assertThat(large.score()).isGreaterThan(small.score());
    }
}
