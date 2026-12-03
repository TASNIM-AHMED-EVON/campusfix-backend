package com.campusfix.state;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.campusfix.enums.RequestStatus;

/** Maps the status stored in the database to the state object that implements its rules. */
@Component
public class RequestStateResolver {

    private final Map<RequestStatus, RequestState> states = new EnumMap<>(RequestStatus.class);

    public RequestStateResolver(List<RequestState> registeredStates) {
        for (RequestState state : registeredStates) {
            if (states.put(state.status(), state) != null) {
                throw new IllegalStateException("More than one RequestState registered for " + state.status());
            }
        }
    }

    public RequestState resolve(RequestStatus status) {
        RequestState state = states.get(status);
        if (state == null) {
            throw new IllegalStateException("No RequestState registered for " + status);
        }
        return state;
    }
}
