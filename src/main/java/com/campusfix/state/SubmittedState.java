package com.campusfix.state;

import org.springframework.stereotype.Component;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.exception.InvalidRequestException;

/** Waiting for an admin. The only legal action is assign. */
@Component
public class SubmittedState extends AbstractRequestState {

    @Override
    public RequestStatus status() {
        return RequestStatus.SUBMITTED;
    }

    @Override
    public RequestStatus assign(ServiceRequest request, User staff) {
        if (staff == null) {
            throw new InvalidRequestException("A maintenance staff member is required to assign a request");
        }
        request.setAssignedStaff(staff);
        return moveTo(request, RequestStatus.ASSIGNED);
    }
}
