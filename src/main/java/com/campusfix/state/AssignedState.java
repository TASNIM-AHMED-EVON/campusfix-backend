package com.campusfix.state;

import org.springframework.stereotype.Component;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.RequestStatus;

/** A staff member has been chosen. They can start work or reject the assignment. */
@Component
public class AssignedState extends AbstractRequestState {

    @Override
    public RequestStatus status() {
        return RequestStatus.ASSIGNED;
    }

    @Override
    public RequestStatus startWork(ServiceRequest request) {
        return moveTo(request, RequestStatus.IN_PROGRESS);
    }

    @Override
    public RequestStatus reject(ServiceRequest request) {
        request.setAssignedStaff(null);
        return moveTo(request, RequestStatus.SUBMITTED);
    }
}
