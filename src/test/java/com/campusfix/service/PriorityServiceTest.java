package com.campusfix.service;

import static com.campusfix.support.TestRequests.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.PriorityLevel;
import com.campusfix.enums.Severity;
import com.campusfix.strategy.PriorityResult;
import com.campusfix.strategy.PriorityStrategy;
import com.campusfix.strategy.PriorityStrategyResolver;

@ExtendWith(MockitoExtension.class)
class PriorityServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");

    @Mock
    private PriorityStrategyResolver resolver;

    @Mock
    private PriorityStrategy strategy;

    private PriorityService service;
    private ServiceRequest request;

    @BeforeEach
    void setUp() {
        service = new PriorityService(resolver, Clock.fixed(NOW, ZoneOffset.UTC));
        request = request(Severity.HIGH, 45, "NETWORK", NOW);
    }

    @Test
    void storesCalculatedScoreAndLevelOnTheRequest() {
        when(resolver.resolve(request)).thenReturn(strategy);
        when(strategy.calculate(request, NOW)).thenReturn(new PriorityResult(30, PriorityLevel.CRITICAL));

        PriorityResult result = service.applyPriority(request);

        assertThat(result.score()).isEqualTo(30);
        assertThat(request.getPriorityScore()).isEqualTo(30);
        assertThat(request.getPriorityLevel()).isEqualTo(PriorityLevel.CRITICAL);
    }

    @Test
    void passesTheClockTimeToTheStrategy() {
        when(resolver.resolve(request)).thenReturn(strategy);
        when(strategy.calculate(request, NOW)).thenReturn(new PriorityResult(10, PriorityLevel.LOW));

        service.applyPriority(request);

        verify(strategy).calculate(request, NOW);
    }

    @Test
    void recalculationOverwritesThePreviousPriority() {
        request.setPriorityScore(5);
        request.setPriorityLevel(PriorityLevel.LOW);
        when(resolver.resolve(request)).thenReturn(strategy);
        when(strategy.calculate(request, NOW)).thenReturn(new PriorityResult(22, PriorityLevel.HIGH));

        service.applyPriority(request);

        assertThat(request.getPriorityScore()).isEqualTo(22);
        assertThat(request.getPriorityLevel()).isEqualTo(PriorityLevel.HIGH);
    }
}
