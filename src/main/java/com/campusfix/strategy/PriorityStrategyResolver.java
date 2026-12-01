package com.campusfix.strategy;

import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.Severity;

/**
 * Chooses which {@link PriorityStrategy} applies to a request:
 * <ol>
 *   <li>CRITICAL electrical or plumbing faults are safety hazards and use the emergency strategy.</li>
 *   <li>Otherwise the configured mode decides (campusfix.priority.mode = BASIC or SEVERITY, default BASIC).</li>
 * </ol>
 */
@Component
public class PriorityStrategyResolver {

    private static final Set<String> HAZARD_CATEGORIES = Set.of("ELECTRICAL", "PLUMBING");

    private final BasicPriorityStrategy basicStrategy;
    private final SeverityBasedPriorityStrategy severityStrategy;
    private final EmergencyPriorityStrategy emergencyStrategy;
    private final String mode;

    public PriorityStrategyResolver(
            BasicPriorityStrategy basicStrategy,
            SeverityBasedPriorityStrategy severityStrategy,
            EmergencyPriorityStrategy emergencyStrategy,
            @Value("${campusfix.priority.mode:BASIC}") String mode) {
        this.basicStrategy = basicStrategy;
        this.severityStrategy = severityStrategy;
        this.emergencyStrategy = emergencyStrategy;
        this.mode = mode;
    }

    public PriorityStrategy resolve(ServiceRequest request) {
        if (isEmergency(request)) {
            return emergencyStrategy;
        }
        if ("SEVERITY".equalsIgnoreCase(mode)) {
            return severityStrategy;
        }
        return basicStrategy;
    }

    private boolean isEmergency(ServiceRequest request) {
        return request.getSeverity() == Severity.CRITICAL
                && request.getCategory() != null
                && request.getCategory().getName() != null
                && HAZARD_CATEGORIES.contains(request.getCategory().getName().toUpperCase());
    }
}
