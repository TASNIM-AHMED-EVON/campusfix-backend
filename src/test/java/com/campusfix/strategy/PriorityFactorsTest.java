package com.campusfix.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PriorityFactorsTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");

    @ParameterizedTest
    @CsvSource({"1,1", "5,1", "6,2", "20,2", "21,3", "50,3", "51,4", "500,4"})
    void affectedPeopleAreGroupedIntoFourLevels(int people, int expectedLevel) {
        assertThat(PriorityFactors.affectedPeopleLevel(people)).isEqualTo(expectedLevel);
    }

    @ParameterizedTest
    @CsvSource({"0,0", "11,0", "12,1", "24,2", "71,5", "72,6", "720,6"})
    void waitingScoreGrowsEveryTwelveHoursAndIsCapped(long hours, int expectedScore) {
        Instant createdAt = NOW.minus(Duration.ofHours(hours));
        assertThat(PriorityFactors.waitingScore(createdAt, NOW)).isEqualTo(expectedScore);
    }

    @Test
    void waitingScoreIsZeroWhenRequestIsNotSavedYet() {
        assertThat(PriorityFactors.waitingScore(null, NOW)).isZero();
    }

    @Test
    void waitingScoreIsZeroWhenCreatedAfterNow() {
        assertThat(PriorityFactors.waitingScore(NOW.plus(Duration.ofHours(5)), NOW)).isZero();
    }
}
