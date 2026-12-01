package com.campusfix.strategy;

import static com.campusfix.support.TestRequests.request;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.campusfix.enums.PriorityLevel;
import com.campusfix.enums.Severity;

class SeverityBasedPriorityStrategyTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");

    private final SeverityBasedPriorityStrategy strategy = new SeverityBasedPriorityStrategy();

    @ParameterizedTest
    @CsvSource({
            "LOW,LOW",
            "MEDIUM,MEDIUM",
            "HIGH,HIGH",
            "CRITICAL,CRITICAL"
    })
    void severityAloneDecidesTheLevel(Severity severity, PriorityLevel expectedLevel) {
        // Same severity must give the same level for a tiny group and for a huge, long-waiting one
        PriorityResult small = strategy.calculate(request(severity, 1, "NETWORK", NOW), NOW);
        PriorityResult huge = strategy.calculate(
                request(severity, 100, "NETWORK", NOW.minus(Duration.ofDays(30))), NOW);

        assertThat(small.level()).isEqualTo(expectedLevel);
        assertThat(huge.level()).isEqualTo(expectedLevel);
    }

    @Test
    void bonusFromPeopleAndWaitingIsCapped() {
        PriorityResult result = strategy.calculate(
                request(Severity.HIGH, 100, "NETWORK", NOW.minus(Duration.ofDays(30))), NOW);

        assertThat(result.score()).isEqualTo(39);
        assertThat(result.level()).isEqualTo(PriorityLevel.HIGH);
    }

    @Test
    void moreAffectedPeopleRaisesTheScoreWithinTheSameLevel() {
        PriorityResult few = strategy.calculate(request(Severity.LOW, 1, "FURNITURE", NOW), NOW);
        PriorityResult many = strategy.calculate(request(Severity.LOW, 60, "FURNITURE", NOW), NOW);

        assertThat(many.score()).isGreaterThan(few.score());
        assertThat(many.level()).isEqualTo(few.level());
    }
}
