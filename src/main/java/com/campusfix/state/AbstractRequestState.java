package com.campusfix.state;

import java.time.Instant;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.exception.InvalidStatusTransitionException;

/**
 * Every action is illegal by default. Concrete states override only the actions they allow,
 * so the list of valid transitions is visible in one place per status.
 */
abstract class AbstractRequestState implements RequestState {

    @Override
    public RequestStatus assign(ServiceRequest request, User staff) {
        throw invalid("assign");
    }

    @Override
    public RequestStatus reject(ServiceRequest request) {
        throw invalid("reject");
    }

    @Override
    public RequestStatus startWork(ServiceRequest request) {
        throw invalid("start work on");
    }

    @Override
    public RequestStatus resolve(ServiceRequest request, String resolutionNotes, Instant now) {
        throw invalid("resolve");
    }

    @Override
    public RequestStatus reopen(ServiceRequest request) {
        throw invalid("reopen");
    }

    @Override
    public RequestStatus close(ServiceRequest request, Instant now) {
        throw invalid("close");
    }

    protected InvalidStatusTransitionException invalid(String action) {
        return new InvalidStatusTransitionException(status(), action);
    }

    protected RequestStatus moveTo(ServiceRequest request, RequestStatus newStatus) {
        request.setStatus(newStatus);
        return newStatus;
    }
}
