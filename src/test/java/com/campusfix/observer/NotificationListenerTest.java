package com.campusfix.observer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.campusfix.entity.Notification;
import com.campusfix.entity.Role;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.repository.NotificationRepository;
import com.campusfix.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class NotificationListenerTest {

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private NotificationListener listener;

    private User user(long id, String name, RoleName role) {
        return User.builder().id(id).name(name).email("u" + id + "@campus.edu").password("HASHED")
                .role(Role.builder().id(id).name(role).build()).build();
    }

    private final User sam = user(1L, "Sam", RoleName.USER);
    private final User staff = user(7L, "Staff Seven", RoleName.MAINTENANCE);
    private final User admin1 = user(3L, "Admin One", RoleName.ADMIN);
    private final User admin2 = user(4L, "Admin Two", RoleName.ADMIN);

    private ServiceRequest request(User assignedStaff) {
        return ServiceRequest.builder().id(10L).title("Wi-Fi down").requester(sam).assignedStaff(assignedStaff).build();
    }

    private List<Notification> savedNotifications(int expected) {
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, times(expected)).save(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void aNewRequestNotifiesEveryAdmin() {
        when(userRepository.findByRoleNameAndActiveTrue(RoleName.ADMIN)).thenReturn(List.of(admin1, admin2));

        listener.onStatusChanged(new RequestStatusChangedEvent(request(null), null, RequestStatus.SUBMITTED, sam, null));

        List<Notification> saved = savedNotifications(2);
        assertThat(saved).extracting(n -> n.getUser().getId()).containsExactly(3L, 4L);
        assertThat(saved.get(0).getMessage()).contains("#10").contains("Wi-Fi down");
    }

    @Test
    void noAdminsMeansNoNotifications() {
        when(userRepository.findByRoleNameAndActiveTrue(RoleName.ADMIN)).thenReturn(List.of());

        listener.onStatusChanged(new RequestStatusChangedEvent(request(null), null, RequestStatus.SUBMITTED, sam, null));

        verify(notificationRepository, never()).save(org.mockito.ArgumentMatchers.any(Notification.class));
    }

    @Test
    void assigningNotifiesTheStaffMemberAndTheRequester() {
        listener.onStatusChanged(new RequestStatusChangedEvent(
                request(staff), RequestStatus.SUBMITTED, RequestStatus.ASSIGNED, admin1, null));

        List<Notification> saved = savedNotifications(2);
        assertThat(saved.get(0).getUser()).isSameAs(staff);
        assertThat(saved.get(0).getMessage()).contains("You have been assigned request #10");
        assertThat(saved.get(1).getUser()).isSameAs(sam);
        assertThat(saved.get(1).getMessage()).contains("assigned to Staff Seven");
    }

    @Test
    void startingWorkNotifiesTheRequester() {
        listener.onStatusChanged(new RequestStatusChangedEvent(
                request(staff), RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS, staff, null));

        List<Notification> saved = savedNotifications(1);
        assertThat(saved.get(0).getUser()).isSameAs(sam);
        assertThat(saved.get(0).getMessage()).contains("IN_PROGRESS");
    }

    @Test
    void resolvingAsksTheRequesterToConfirm() {
        listener.onStatusChanged(new RequestStatusChangedEvent(
                request(staff), RequestStatus.IN_PROGRESS, RequestStatus.RESOLVED, staff, "Fixed"));

        List<Notification> saved = savedNotifications(1);
        assertThat(saved.get(0).getUser()).isSameAs(sam);
        assertThat(saved.get(0).getMessage()).contains("RESOLVED").contains("confirm");
    }

    @Test
    void closingNotifiesTheStaffMember() {
        listener.onStatusChanged(new RequestStatusChangedEvent(
                request(staff), RequestStatus.RESOLVED, RequestStatus.CLOSED, sam, null));

        List<Notification> saved = savedNotifications(1);
        assertThat(saved.get(0).getUser()).isSameAs(staff);
    }

    @Test
    void closingARequestWithoutStaffNotifiesNobody() {
        listener.onStatusChanged(new RequestStatusChangedEvent(
                request(null), RequestStatus.RESOLVED, RequestStatus.CLOSED, sam, null));

        verifyNoInteractions(notificationRepository);
    }

    @Test
    void aRejectedAssignmentNotifiesAdminsWithTheReason() {
        when(userRepository.findByRoleNameAndActiveTrue(RoleName.ADMIN)).thenReturn(List.of(admin1));

        listener.onStatusChanged(new RequestStatusChangedEvent(
                request(null), RequestStatus.ASSIGNED, RequestStatus.SUBMITTED, staff, "Not my area"));

        List<Notification> saved = savedNotifications(1);
        assertThat(saved.get(0).getUser()).isSameAs(admin1);
        assertThat(saved.get(0).getMessage()).isEqualTo("Staff Seven rejected request #10: Not my area");
    }

    @Test
    void aReportedProblemNotifiesAdmins() {
        when(userRepository.findByRoleNameAndActiveTrue(RoleName.ADMIN)).thenReturn(List.of(admin1));

        listener.onStatusChanged(new RequestStatusChangedEvent(
                request(null), RequestStatus.RESOLVED, RequestStatus.SUBMITTED, sam, null));

        List<Notification> saved = savedNotifications(1);
        assertThat(saved.get(0).getMessage()).contains("not fixed").contains("#10");
    }
}
