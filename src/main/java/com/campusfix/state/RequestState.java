package com.campusfix.state;

import java.time.Instant;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;

/**
 * State pattern: one implementation per request status. Each state decides which actions are legal.
 * A legal action updates the request and returns its new status; an illegal one throws
 * InvalidStatusTransitionException and leaves the request untouched.
 */
public interface RequestState {

    /** The status this state represents. */
    RequestStatus status();

    /** SUBMITTED to ASSIGNED: an admin assigns a maintenance staff member. */
    RequestStatus assign(ServiceRequest request, User staff);

    /** ASSIGNED to SUBMITTED: the staff member rejects the assignment, so the admin must reassign. */
    RequestStatus reject(ServiceRequest request);

    /** ASSIGNED to IN_PROGRESS: the staff member starts the repair. */
    RequestStatus startWork(ServiceRequest request);

    /** IN_PROGRESS to RESOLVED: the staff member records the repair notes. */
    RequestStatus resolve(ServiceRequest request, String resolutionNotes, Instant now);

    /** RESOLVED to SUBMITTED: the requester reports the problem is not fixed, so the admin reviews it again. */
    RequestStatus reopen(ServiceRequest request);

    /** RESOLVED to CLOSED: the requester confirms the fix. */
    RequestStatus close(ServiceRequest request, Instant now);
}
