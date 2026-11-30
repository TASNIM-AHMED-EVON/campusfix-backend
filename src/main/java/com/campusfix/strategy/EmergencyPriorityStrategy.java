package com.campusfix.strategy;

import java.time.Instant;

import org.springframework.stereotype.Component;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.PriorityLevel;

/**
 * Safety-hazard strategy: always CRITICAL, with a base score of 100 so emergencies
 * always sort above normal requests. Severity and head-count still order emergencies among themselves.
 */
@Component
public class EmergencyPriorityStrategy implements PriorityStrategy {

    static final int EMERGENCY_BASE_SCORE = 100;

    @Override
    public PriorityResult calculate(ServiceRequest request, Instant now) {
        int score = EMERGENCY_BASE_SCORE
                + request.getSeverity().getWeight() * 5
                + PriorityFactors.affectedPeopleLevel(request.getAffectedPeople()) * 3;
        return new PriorityResult(score, PriorityLevel.CRITICAL);
    }
}
