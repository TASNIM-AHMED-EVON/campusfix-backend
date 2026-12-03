package com.campusfix.observer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.campusfix.entity.Assignment;
import com.campusfix.entity.Role;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.repository.AssignmentRepository;

@ExtendWith(MockitoExtension.class)
class AssignmentListenerTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");

    @Mock
    private AssignmentRepository assignmentRepository;

    private AssignmentListener listener() {
        return new AssignmentListener(assignmentRepository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private User user(long id, RoleName role) {
        return User.builder().id(id).name("User " + id).email("u" + id + "@campus.edu").password("HASHED")
                .role(Role.builder().id(id).name(role).build()).build();
    }

    private final User admin = user(3L, RoleName.ADMIN);
    private final User staff = user(7L, RoleName.MAINTENANCE);

    private ServiceRequest request() {
        return ServiceRequest.builder().id(10L).assignedStaff(staff).build();
    }

    @Test
    void assigningRecordsWhoAssignedWhomAndWhen() {
        ServiceRequest request = request();

        listener().onStatusChanged(new RequestStatusChangedEvent(
                request, RequestStatus.SUBMITTED, RequestStatus.ASSIGNED, admin, null));

        ArgumentCaptor<Assignment> saved = ArgumentCaptor.forClass(Assignment.class);
        verify(assignmentRepository).save(saved.capture());
        assertThat(saved.getValue().getRequest()).isSameAs(request);
        assertThat(saved.getValue().getStaff()).isSameAs(staff);
        assertThat(saved.getValue().getAssignedBy()).isSameAs(admin);
        assertThat(saved.getValue().getAssignedAt()).isEqualTo(NOW);
    }

    @Test
    void startingWorkMarksTheAssignmentAsAccepted() {
        Assignment assignment = Assignment.builder().id(1L).staff(staff).assignedAt(NOW.minusSeconds(60)).build();
        when(assignmentRepository.findFirstByRequestIdOrderByAssignedAtDesc(10L)).thenReturn(Optional.of(assignment));

        listener().onStatusChanged(new RequestStatusChangedEvent(
                request(), RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS, staff, null));

        assertThat(assignment.getAcceptedAt()).isEqualTo(NOW);
        verify(assignmentRepository).save(assignment);
    }

    @Test
    void rejectingRecordsTheTimeAndTheReason() {
        Assignment assignment = Assignment.builder().id(1L).staff(staff).assignedAt(NOW.minusSeconds(60)).build();
        when(assignmentRepository.findFirstByRequestIdOrderByAssignedAtDesc(10L)).thenReturn(Optional.of(assignment));

        listener().onStatusChanged(new RequestStatusChangedEvent(
                request(), RequestStatus.ASSIGNED, RequestStatus.SUBMITTED, staff, "Not my area"));

        assertThat(assignment.getRejectedAt()).isEqualTo(NOW);
        assertThat(assignment.getRejectionReason()).isEqualTo("Not my area");
        assertThat(assignment.getAcceptedAt()).isNull();
    }

    @Test
    void startingWorkWithoutAnAssignmentRecordSavesNothing() {
        when(assignmentRepository.findFirstByRequestIdOrderByAssignedAtDesc(10L)).thenReturn(Optional.empty());

        listener().onStatusChanged(new RequestStatusChangedEvent(
                request(), RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS, staff, null));

        verify(assignmentRepository, never()).save(org.mockito.ArgumentMatchers.any(Assignment.class));
    }

    @Test
    void otherTransitionsAreIgnored() {
        listener().onStatusChanged(new RequestStatusChangedEvent(
                request(), RequestStatus.IN_PROGRESS, RequestStatus.RESOLVED, staff, "Fixed"));
        listener().onStatusChanged(new RequestStatusChangedEvent(
                request(), null, RequestStatus.SUBMITTED, admin, null));

        verifyNoInteractions(assignmentRepository);
    }
}
