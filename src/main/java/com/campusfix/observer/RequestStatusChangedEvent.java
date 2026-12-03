package com.campusfix.observer;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;

/**
 * Observer pattern: published whenever a request is created or changes status.
 * The service that changes the request does not know who reacts to the event.
 *
 * @param from    previous status, or null when the request has just been created
 * @param actor   the user who caused the change
 * @param remarks optional text, for example the reason an assignment was rejected
 */
public record RequestStatusChangedEvent(
        ServiceRequest request,
        RequestStatus from,
        RequestStatus to,
        User actor,
        String remarks) {
}
