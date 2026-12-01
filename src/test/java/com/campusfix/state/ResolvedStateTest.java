package com.campusfix.state;

import static com.campusfix.state.StateTestData.NOW;
import static com.campusfix.state.StateTestData.requestWithStatus;
import static com.campusfix.state.StateTestData.staff;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.RequestStatus;

class ResolvedStateTest {

    private final ResolvedState state = new ResolvedState();

    private ServiceRequest resolvedRequest() {
        ServiceRequest request = requestWithStatus(RequestStatus.RESOLVED);
        request.setAssignedStaff(staff());
        request.setResolutionNotes("Network switch replaced");
        request.setResolvedAt(NOW.minusSeconds(3600));
        return request;
    }

    @Test
    void closeRecordsTheClosingTime() {
        ServiceRequest request = resolvedRequest();

        RequestStatus result = state.close(request, NOW);

        assertThat(result).isEqualTo(RequestStatus.CLOSED);
        assertThat(request.getClosedAt()).isEqualTo(NOW);
    }

    @Test
    void reopenSendsTheRequestBackToTheAdminQueue() {
        ServiceRequest request = resolvedRequest();

        RequestStatus result = state.reopen(request);

        assertThat(result).isEqualTo(RequestStatus.SUBMITTED);
        assertThat(request.getAssignedStaff()).isNull();
        assertThat(request.getResolvedAt()).isNull();
    }

    @Test
    void reopenKeepsThePreviousResolutionNotesForTheAdmin() {
        ServiceRequest request = resolvedRequest();

        state.reopen(request);

        assertThat(request.getResolutionNotes()).isEqualTo("Network switch replaced");
    }
}
