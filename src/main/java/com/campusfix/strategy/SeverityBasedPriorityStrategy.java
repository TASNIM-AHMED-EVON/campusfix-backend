package com.campusfix.strategy;

import java.time.Instant;

import org.springframework.stereotype.Component;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.PriorityLevel;

/**
 * Severity decides the level; affected people and waiting time only order requests
 * that share the same severity (their combined bonus is capped at 9 points).
 */
@Component
public class SeverityBasedPriorityStrategy implements PriorityStrategy {

    static final int SEVERITY_FACTOR = 10;
    static final int MAX_BONUS = 9;

    @Override
    public PriorityResult calculate(ServiceRequest request, Instant now) {
        int bonus = Math.min(
                PriorityFactors.affectedPeopleLevel(request.getAffectedPeople())
                        + PriorityFactors.waitingScore(request.getCreatedAt(), now),
                MAX_BONUS);
        int score = request.getSeverity().getWeight() * SEVERITY_FACTOR + bonus;
        return new PriorityResult(score, toLevel(score));
    }

    private PriorityLevel toLevel(int score) {
        if (score >= 40) {
            return PriorityLevel.CRITICAL;
        }
        if (score >= 30) {
            return PriorityLevel.HIGH;
        }
        if (score >= 20) {
            return PriorityLevel.MEDIUM;
        }
        return PriorityLevel.LOW;
    }
}
