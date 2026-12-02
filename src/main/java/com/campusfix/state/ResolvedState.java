package com.campusfix.state;

import java.time.Instant;

import org.springframework.stereotype.Component;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.RequestStatus;

/** Repaired, waiting for the requester. They can confirm (close) or report that it is not fixed (reopen). */
@Component
public class ResolvedState extends AbstractRequestState {

    @Override
    public RequestStatus status() {
        return RequestStatus.RESOLVED;
    }

    @Override
    public RequestStatus close(ServiceRequest request, Instant now) {
        request.setClosedAt(now);
        return moveTo(request, RequestStatus.CLOSED);
    }

    @Override
    public RequestStatus reopen(ServiceRequest request) {
        // Back to the admin queue. The previous resolution notes stay so the admin can see what was tried.
        request.setAssignedStaff(null);
        request.setResolvedAt(null);
        return moveTo(request, RequestStatus.SUBMITTED);
    }
}
