package com.campusfix.state;

import java.time.Instant;
import java.util.List;

import com.campusfix.entity.Role;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;

/** Shared builders for the state tests. */
final class StateTestData {

    static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");

    private StateTestData() {
    }

    static ServiceRequest requestWithStatus(RequestStatus status) {
        return ServiceRequest.builder().status(status).build();
    }

    static User staff() {
        return User.builder()
                .id(7L).name("Maintenance Staff").email("staff@campus.edu").password("HASHED")
                .role(Role.builder().id(2L).name(RoleName.MAINTENANCE).build())
                .build();
    }

    static RequestStateResolver allStates() {
        return new RequestStateResolver(List.of(
                new SubmittedState(), new AssignedState(), new InProgressState(),
                new ResolvedState(), new ClosedState()));
    }
}
