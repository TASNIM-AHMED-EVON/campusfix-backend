package com.campusfix.strategy;

import java.time.Instant;

import org.springframework.stereotype.Component;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.PriorityLevel;

/**
 * Default strategy: score = severity x 5 + affected-people level x 3 + waiting score.
 * Possible scores run from 8 to 38.
 */
@Component
public class BasicPriorityStrategy implements PriorityStrategy {

    static final int SEVERITY_FACTOR = 5;
    static final int AFFECTED_PEOPLE_FACTOR = 3;

    static final int CRITICAL_THRESHOLD = 24;
    static final int HIGH_THRESHOLD = 18;
    static final int MEDIUM_THRESHOLD = 11;

    @Override
    public PriorityResult calculate(ServiceRequest request, Instant now) {
        int score = request.getSeverity().getWeight() * SEVERITY_FACTOR
                + PriorityFactors.affectedPeopleLevel(request.getAffectedPeople()) * AFFECTED_PEOPLE_FACTOR
                + PriorityFactors.waitingScore(request.getCreatedAt(), now);
        return new PriorityResult(score, toLevel(score));
    }

    private PriorityLevel toLevel(int score) {
        if (score >= CRITICAL_THRESHOLD) {
            return PriorityLevel.CRITICAL;
        }
        if (score >= HIGH_THRESHOLD) {
            return PriorityLevel.HIGH;
        }
        if (score >= MEDIUM_THRESHOLD) {
            return PriorityLevel.MEDIUM;
        }
        return PriorityLevel.LOW;
    }
}
