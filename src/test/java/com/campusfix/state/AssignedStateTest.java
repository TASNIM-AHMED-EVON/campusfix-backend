package com.campusfix.state;

import static com.campusfix.state.StateTestData.requestWithStatus;
import static com.campusfix.state.StateTestData.staff;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.RequestStatus;

class AssignedStateTest {

    private final AssignedState state = new AssignedState();

    @Test
    void startWorkMovesToInProgressAndKeepsTheStaffMember() {
        ServiceRequest request = requestWithStatus(RequestStatus.ASSIGNED);
        request.setAssignedStaff(staff());

        RequestStatus result = state.startWork(request);

        assertThat(result).isEqualTo(RequestStatus.IN_PROGRESS);
        assertThat(request.getAssignedStaff()).isNotNull();
    }

    @Test
    void rejectingReturnsTheRequestToTheAdminQueueWithoutAStaffMember() {
        ServiceRequest request = requestWithStatus(RequestStatus.ASSIGNED);
        request.setAssignedStaff(staff());

        RequestStatus result = state.reject(request);

        assertThat(result).isEqualTo(RequestStatus.SUBMITTED);
        assertThat(request.getAssignedStaff()).isNull();
    }
}
