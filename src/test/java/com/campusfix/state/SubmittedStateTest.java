package com.campusfix.state;

import static com.campusfix.state.StateTestData.requestWithStatus;
import static com.campusfix.state.StateTestData.staff;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.RequestStatus;
import com.campusfix.exception.InvalidRequestException;

class SubmittedStateTest {

    private final SubmittedState state = new SubmittedState();

    @Test
    void assignRecordsTheStaffMemberAndMovesToAssigned() {
        ServiceRequest request = requestWithStatus(RequestStatus.SUBMITTED);

        RequestStatus result = state.assign(request, staff());

        assertThat(result).isEqualTo(RequestStatus.ASSIGNED);
        assertThat(request.getAssignedStaff().getEmail()).isEqualTo("staff@campus.edu");
    }

    @Test
    void assignRequiresAStaffMember() {
        ServiceRequest request = requestWithStatus(RequestStatus.SUBMITTED);

        assertThatThrownBy(() -> state.assign(request, null))
                .isInstanceOf(InvalidRequestException.class);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.SUBMITTED);
        assertThat(request.getAssignedStaff()).isNull();
    }

    @Test
    void reportsItsOwnStatus() {
        assertThat(state.status()).isEqualTo(RequestStatus.SUBMITTED);
    }
}
