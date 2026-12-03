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

class BasicPriorityStrategyTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");

    private final BasicPriorityStrategy strategy = new BasicPriorityStrategy();

    @Test
    void lowSeverityAndFewPeopleIsLowPriority() {
        PriorityResult result = strategy.calculate(request(Severity.LOW, 1, "FURNITURE", NOW), NOW);

        assertThat(result.score()).isEqualTo(8);
        assertThat(result.level()).isEqualTo(PriorityLevel.LOW);
    }

    @Test
    void mediumSeverityAndSmallGroupIsMediumPriority() {
        PriorityResult result = strategy.calculate(request(Severity.MEDIUM, 10, "FURNITURE", NOW), NOW);

        assertThat(result.score()).isEqualTo(16);
        assertThat(result.level()).isEqualTo(PriorityLevel.MEDIUM);
    }

    @Test
    void highSeverityAffectingManyPeopleIsCritical() {
        // Example from the demo: Wi-Fi down in a lab used by 45 people
        PriorityResult result = strategy.calculate(request(Severity.HIGH, 45, "NETWORK", NOW), NOW);

        assertThat(result.score()).isEqualTo(24);
        assertThat(result.level()).isEqualTo(PriorityLevel.CRITICAL);
    }

    @Test
    void criticalSeverityForOnePersonIsHighButNotCritical() {
        PriorityResult result = strategy.calculate(request(Severity.CRITICAL, 1, "NETWORK", NOW), NOW);

        assertThat(result.score()).isEqualTo(23);
        assertThat(result.level()).isEqualTo(PriorityLevel.HIGH);
    }

    @Test
    void waitingTimeCanPushARequestIntoTheNextLevel() {
        Instant createdAt = NOW.minus(Duration.ofHours(12));

        PriorityResult result = strategy.calculate(request(Severity.CRITICAL, 1, "NETWORK", createdAt), NOW);

        assertThat(result.score()).isEqualTo(24);
        assertThat(result.level()).isEqualTo(PriorityLevel.CRITICAL);
    }

    @Test
    void waitingTimeBonusIsCapped() {
        Instant createdAt = NOW.minus(Duration.ofDays(30));

        PriorityResult result = strategy.calculate(request(Severity.LOW, 1, "FURNITURE", createdAt), NOW);

        assertThat(result.score()).isEqualTo(14);
        assertThat(result.level()).isEqualTo(PriorityLevel.MEDIUM);
    }

    @Test
    void unsavedRequestHasNoWaitingBonus() {
        PriorityResult result = strategy.calculate(request(Severity.LOW, 1, "FURNITURE", null), NOW);

        assertThat(result.score()).isEqualTo(8);
    }

    @ParameterizedTest
    @CsvSource({
            "LOW,1,0,8,LOW",
            "LOW,1,24,10,LOW",
            "LOW,1,36,11,MEDIUM",
            "LOW,60,0,17,MEDIUM",
            "HIGH,1,0,18,HIGH",
            "MEDIUM,30,0,19,HIGH",
            "CRITICAL,1,0,23,HIGH",
            "CRITICAL,60,0,32,CRITICAL"
    })
    void scoreAndLevelAtBoundaries(Severity severity, int people, long hoursWaiting,
                                   int expectedScore, PriorityLevel expectedLevel) {
        Instant createdAt = NOW.minus(Duration.ofHours(hoursWaiting));

        PriorityResult result = strategy.calculate(request(severity, people, "NETWORK", createdAt), NOW);

        assertThat(result.score()).isEqualTo(expectedScore);
        assertThat(result.level()).isEqualTo(expectedLevel);
    }
}
