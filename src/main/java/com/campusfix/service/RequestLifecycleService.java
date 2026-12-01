package com.campusfix.service;

import java.time.Clock;

import org.springframework.stereotype.Service;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.state.RequestStateResolver;
import com.campusfix.state.StatusTransition;

import lombok.RequiredArgsConstructor;

/**
 * Moves a request through its lifecycle by delegating to the state for its current status.
 * It only changes the in-memory request; saving it and checking who may act happen in the calling service.
 */
@Service
@RequiredArgsConstructor
public class RequestLifecycleService {

    private final RequestStateResolver stateResolver;
    private final Clock clock;

    public StatusTransition assign(ServiceRequest request, User staff) {
        RequestStatus from = request.getStatus();
        RequestStatus to = stateResolver.resolve(from).assign(request, staff);
        return new StatusTransition(from, to);
    }

    public StatusTransition reject(ServiceRequest request) {
        RequestStatus from = request.getStatus();
        RequestStatus to = stateResolver.resolve(from).reject(request);
        return new StatusTransition(from, to);
    }

    public StatusTransition startWork(ServiceRequest request) {
        RequestStatus from = request.getStatus();
        RequestStatus to = stateResolver.resolve(from).startWork(request);
        return new StatusTransition(from, to);
    }

    public StatusTransition resolve(ServiceRequest request, String resolutionNotes) {
        RequestStatus from = request.getStatus();
        RequestStatus to = stateResolver.resolve(from).resolve(request, resolutionNotes, clock.instant());
        return new StatusTransition(from, to);
    }

    public StatusTransition reopen(ServiceRequest request) {
        RequestStatus from = request.getStatus();
        RequestStatus to = stateResolver.resolve(from).reopen(request);
        return new StatusTransition(from, to);
    }

    public StatusTransition close(ServiceRequest request) {
        RequestStatus from = request.getStatus();
        RequestStatus to = stateResolver.resolve(from).close(request, clock.instant());
        return new StatusTransition(from, to);
    }
}
