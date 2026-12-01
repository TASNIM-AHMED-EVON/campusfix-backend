package com.campusfix.strategy;

import java.time.Instant;

import com.campusfix.entity.ServiceRequest;

/**
 * Strategy pattern: each implementation is one way of turning a request into a priority.
 * Services depend on this interface only, so the formula can change without touching them.
 */
public interface PriorityStrategy {

    PriorityResult calculate(ServiceRequest request, Instant now);
}
