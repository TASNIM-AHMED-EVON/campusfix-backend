package com.campusfix.strategy;

import static com.campusfix.support.TestRequests.request;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.campusfix.enums.Severity;

class PriorityStrategyResolverTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");

    private final BasicPriorityStrategy basic = new BasicPriorityStrategy();
    private final SeverityBasedPriorityStrategy severity = new SeverityBasedPriorityStrategy();
    private final EmergencyPriorityStrategy emergency = new EmergencyPriorityStrategy();

    private PriorityStrategyResolver resolverWithMode(String mode) {
        return new PriorityStrategyResolver(basic, severity, emergency, mode);
    }

    @Test
    void criticalElectricalFaultUsesEmergencyStrategy() {
        var chosen = resolverWithMode("BASIC").resolve(request(Severity.CRITICAL, 5, "ELECTRICAL", NOW));

        assertThat(chosen).isSameAs(emergency);
    }

    @Test
    void criticalPlumbingFaultUsesEmergencyStrategy() {
        var chosen = resolverWithMode("BASIC").resolve(request(Severity.CRITICAL, 5, "PLUMBING", NOW));

        assertThat(chosen).isSameAs(emergency);
    }

    @Test
    void criticalNetworkFaultIsNotAnEmergency() {
        var chosen = resolverWithMode("BASIC").resolve(request(Severity.CRITICAL, 5, "NETWORK", NOW));

        assertThat(chosen).isSameAs(basic);
    }

    @Test
    void nonCriticalElectricalFaultIsNotAnEmergency() {
        var chosen = resolverWithMode("BASIC").resolve(request(Severity.HIGH, 5, "ELECTRICAL", NOW));

        assertThat(chosen).isSameAs(basic);
    }

    @Test
    void severityModeSelectsSeverityBasedStrategy() {
        var chosen = resolverWithMode("SEVERITY").resolve(request(Severity.HIGH, 5, "NETWORK", NOW));

        assertThat(chosen).isSameAs(severity);
    }

    @Test
    void modeIsNotCaseSensitive() {
        var chosen = resolverWithMode("severity").resolve(request(Severity.LOW, 5, "NETWORK", NOW));

        assertThat(chosen).isSameAs(severity);
    }

    @Test
    void emergencyRuleBeatsConfiguredMode() {
        var chosen = resolverWithMode("SEVERITY").resolve(request(Severity.CRITICAL, 5, "ELECTRICAL", NOW));

        assertThat(chosen).isSameAs(emergency);
    }
}
