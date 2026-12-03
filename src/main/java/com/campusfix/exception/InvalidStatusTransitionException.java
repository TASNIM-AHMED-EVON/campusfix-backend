package com.campusfix.exception;

import com.campusfix.enums.RequestStatus;

/** Thrown when an action is not allowed in the request's current status, e.g. closing a SUBMITTED request. */
public class InvalidStatusTransitionException extends RuntimeException {

    private final RequestStatus currentStatus;
    private final String action;

    public InvalidStatusTransitionException(RequestStatus currentStatus, String action) {
        super("Invalid status transition: cannot " + action + " a request that is " + currentStatus);
        this.currentStatus = currentStatus;
        this.action = action;
    }

    public RequestStatus getCurrentStatus() {
        return currentStatus;
    }

    public String getAction() {
        return action;
    }
}
