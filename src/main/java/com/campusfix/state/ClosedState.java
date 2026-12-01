package com.campusfix.state;

import org.springframework.stereotype.Component;

import com.campusfix.enums.RequestStatus;

/** Terminal state: every action is rejected by the base class. */
@Component
public class ClosedState extends AbstractRequestState {

    @Override
    public RequestStatus status() {
        return RequestStatus.CLOSED;
    }
}
