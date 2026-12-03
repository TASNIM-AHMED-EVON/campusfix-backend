package com.campusfix.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.campusfix.entity.Role;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.exception.InvalidStatusTransitionException;
import com.campusfix.state.AssignedState;
import com.campusfix.state.ClosedState;
import com.campusfix.state.InProgressState;
import com.campusfix.state.RequestState;
import com.campusfix.state.RequestStateResolver;
import com.campusfix.state.ResolvedState;
import com.campusfix.state.StatusTransition;
import com.campusfix.state.SubmittedState;

class RequestLifecycleServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");

    private final RequestStateResolver realResolver = new RequestStateResolver(List.of(
            new SubmittedState(), new AssignedState(), new InProgressState(),
            new ResolvedState(), new ClosedState()));

    private final RequestLifecycleService service =
            new RequestLifecycleService(realResolver, Clock.fixed(NOW, ZoneOffset.UTC));

    private final User staff = User.builder().id(7L).name("Staff").email("staff@campus.edu").password("HASHED")
            .role(Role.builder().id(2L).name(RoleName.MAINTENANCE).build()).build();

    private ServiceRequest newRequest() {
        return ServiceRequest.builder().build();
    }

    @Test
    void aRequestCanTravelTheWholeLifecycle() {
        ServiceRequest request = newRequest();

        assertThat(service.assign(request, staff)).isEqualTo(
                new StatusTransition(RequestStatus.SUBMITTED, RequestStatus.ASSIGNED));
        assertThat(service.startWork(request)).isEqualTo(
                new StatusTransition(RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS));
        assertThat(service.resolve(request, "Network switch replaced")).isEqualTo(
                new StatusTransition(RequestStatus.IN_PROGRESS, RequestStatus.RESOLVED));
        assertThat(service.close(request)).isEqualTo(
                new StatusTransition(RequestStatus.RESOLVED, RequestStatus.CLOSED));

        assertThat(request.getStatus()).isEqualTo(RequestStatus.CLOSED);
        assertThat(request.getResolvedAt()).isEqualTo(NOW);
        assertThat(request.getClosedAt()).isEqualTo(NOW);
    }

    @Test
    void aSubmittedRequestCannotBeClosed() {
        ServiceRequest request = newRequest();

        assertThatThrownBy(() -> service.close(request))
                .isInstanceOf(InvalidStatusTransitionException.class);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.SUBMITTED);
        assertThat(request.getClosedAt()).isNull();
    }

    @Test
    void aClosedRequestCannotBeChangedAgain() {
        ServiceRequest request = newRequest();
        service.assign(request, staff);
        service.startWork(request);
        service.resolve(request, "Fixed");
        service.close(request);

        assertThatThrownBy(() -> service.reopen(request))
                .isInstanceOf(InvalidStatusTransitionException.class);
        assertThatThrownBy(() -> service.assign(request, staff))
                .isInstanceOf(InvalidStatusTransitionException.class);
    }

    @Test
    void aRejectedAssignmentGoesBackToTheAdminQueue() {
        ServiceRequest request = newRequest();
        service.assign(request, staff);

        StatusTransition transition = service.reject(request);

        assertThat(transition.to()).isEqualTo(RequestStatus.SUBMITTED);
        assertThat(request.getAssignedStaff()).isNull();
    }

    @Test
    void aRequestReportedAsNotFixedGoesBackToTheAdminQueue() {
        ServiceRequest request = newRequest();
        service.assign(request, staff);
        service.startWork(request);
        service.resolve(request, "Fixed");

        StatusTransition transition = service.reopen(request);

        assertThat(transition).isEqualTo(new StatusTransition(RequestStatus.RESOLVED, RequestStatus.SUBMITTED));
        assertThat(request.getResolvedAt()).isNull();
    }

    @Test
    void delegatesToTheStateForTheCurrentStatus() {
        RequestStateResolver resolver = mock(RequestStateResolver.class);
        RequestState submittedState = mock(RequestState.class);
        ServiceRequest request = newRequest();
        when(resolver.resolve(RequestStatus.SUBMITTED)).thenReturn(submittedState);
        when(submittedState.assign(request, staff)).thenReturn(RequestStatus.ASSIGNED);

        StatusTransition transition = new RequestLifecycleService(resolver, Clock.fixed(NOW, ZoneOffset.UTC))
                .assign(request, staff);

        verify(submittedState).assign(request, staff);
        assertThat(transition).isEqualTo(new StatusTransition(RequestStatus.SUBMITTED, RequestStatus.ASSIGNED));
    }

    @Test
    void passesTheClockTimeToTheStateWhenResolving() {
        RequestStateResolver resolver = mock(RequestStateResolver.class);
        RequestState inProgressState = mock(RequestState.class);
        ServiceRequest request = ServiceRequest.builder().status(RequestStatus.IN_PROGRESS).build();
        when(resolver.resolve(RequestStatus.IN_PROGRESS)).thenReturn(inProgressState);
        when(inProgressState.resolve(request, "Fixed", NOW)).thenReturn(RequestStatus.RESOLVED);

        new RequestLifecycleService(resolver, Clock.fixed(NOW, ZoneOffset.UTC)).resolve(request, "Fixed");

        verify(inProgressState).resolve(request, "Fixed", NOW);
    }
}
