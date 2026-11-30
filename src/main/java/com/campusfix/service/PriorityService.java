package com.campusfix.service;

import java.time.Clock;

import org.springframework.stereotype.Service;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.strategy.PriorityResult;
import com.campusfix.strategy.PriorityStrategy;
import com.campusfix.strategy.PriorityStrategyResolver;

import lombok.RequiredArgsConstructor;

/** Calculates a request's priority with the right strategy and stores it on the request. */
@Service
@RequiredArgsConstructor
public class PriorityService {

    private final PriorityStrategyResolver resolver;
    private final Clock clock;

    public PriorityResult applyPriority(ServiceRequest request) {
        PriorityStrategy strategy = resolver.resolve(request);
        PriorityResult result = strategy.calculate(request, clock.instant());
        request.setPriorityScore(result.score());
        request.setPriorityLevel(result.level());
        return result;
    }
}
