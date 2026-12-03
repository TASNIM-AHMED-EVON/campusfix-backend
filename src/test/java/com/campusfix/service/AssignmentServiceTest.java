package com.campusfix.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;

import com.campusfix.dto.RequestResponse;
import com.campusfix.entity.Category;
import com.campusfix.entity.Location;
import com.campusfix.entity.Role;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.enums.Severity;
import com.campusfix.exception.InvalidRequestException;
import com.campusfix.exception.InvalidStatusTransitionException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.observer.RequestStatusChangedEvent;
import com.campusfix.repository.ServiceRequestRepository;
import com.campusfix.repository.UserRepository;
import com.campusfix.state.StatusTransition;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssignmentServiceTest {

    @Mock
    private ServiceRequestRepository requestRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RequestLifecycleService lifecycleService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private AssignmentService service;

    private User admin;
    private User staff;
    private User otherStaff;
    private User inactiveStaff;
    private User normalUser;
    private ServiceRequest request;

    private User user(long id, String email, RoleName role, boolean active) {
        return User.builder().id(id).name("User " + id).email(email).password("HASHED").active(active)
                .role(Role.builder().id(id).name(role).build()).build();
    }

    @BeforeEach
    void setUp() {
        admin = user(3L, "admin@campus.edu", RoleName.ADMIN, true);
        staff = user(7L, "staff@campus.edu", RoleName.MAINTENANCE, true);
        otherStaff = user(8L, "staff2@campus.edu", RoleName.MAINTENANCE, true);
        inactiveStaff = user(9L, "gone@campus.edu", RoleName.MAINTENANCE, false);
        normalUser = user(1L, "sam@campus.edu", RoleName.USER, true);
        for (User u : new User[] {admin, staff, otherStaff, inactiveStaff, normalUser}) {
            when(userRepository.findByEmail(u.getEmail())).thenReturn(Optional.of(u));
            when(userRepository.findById(u.getId())).thenReturn(Optional.of(u));
        }

        request = ServiceRequest.builder().id(10L).requester(normalUser)
                .category(Category.builder().id(1L).name("NETWORK").build())
                .location(Location.builder().id(1L).building("CSE Building").floor("2").room("Lab 2").build())
                .title("Wi-Fi down").description("Wi-Fi is not working").severity(Severity.HIGH).affectedPeople(45)
                .status(RequestStatus.SUBMITTED).build();
        when(requestRepository.findById(10L)).thenReturn(Optional.of(request));
        when(requestRepository.save(any(ServiceRequest.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private RequestStatusChangedEvent publishedEvent() {
        ArgumentCaptor<RequestStatusChangedEvent> captor = ArgumentCaptor.forClass(RequestStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        return captor.getValue();
    }

    // ---------- assign ----------

    @Test
    void assigningSavesTheRequestAndAnnouncesItWithTheAdminAsActor() {
        when(lifecycleService.assign(request, staff))
                .thenReturn(new StatusTransition(RequestStatus.SUBMITTED, RequestStatus.ASSIGNED));

        RequestResponse response = service.assign(10L, 7L, "admin@campus.edu");

        verify(requestRepository).save(request);
        RequestStatusChangedEvent event = publishedEvent();
        assertThat(event.from()).isEqualTo(RequestStatus.SUBMITTED);
        assertThat(event.to()).isEqualTo(RequestStatus.ASSIGNED);
        assertThat(event.actor()).isSameAs(admin);
        assertThat(response.id()).isEqualTo(10L);
    }

    @Test
    void aUserWhoIsNotMaintenanceStaffCannotBeAssigned() {
        assertThatThrownBy(() -> service.assign(10L, 1L, "admin@campus.edu"))
                .isInstanceOf(InvalidRequestException.class);

        verifyNoInteractions(lifecycleService, eventPublisher);
    }

    @Test
    void anInactiveStaffMemberCannotBeAssigned() {
        assertThatThrownBy(() -> service.assign(10L, 9L, "admin@campus.edu"))
                .isInstanceOf(InvalidRequestException.class);

        verifyNoInteractions(lifecycleService, eventPublisher);
    }

    @Test
    void assigningAnUnknownStaffMemberIsNotFound() {
        assertThatThrownBy(() -> service.assign(10L, 99L, "admin@campus.edu"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void assigningAnUnknownRequestIsNotFound() {
        assertThatThrownBy(() -> service.assign(99L, 7L, "admin@campus.edu"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void assigningARequestThatIsNotSubmittedIsRejectedAndNotAnnounced() {
        when(lifecycleService.assign(request, staff))
                .thenThrow(new InvalidStatusTransitionException(RequestStatus.IN_PROGRESS, "assign"));

        assertThatThrownBy(() -> service.assign(10L, 7L, "admin@campus.edu"))
                .isInstanceOf(InvalidStatusTransitionException.class);

        verify(requestRepository, never()).save(any(ServiceRequest.class));
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    // ---------- reject ----------

    @Test
    void rejectingPassesTheTrimmedReasonAsRemarks() {
        request.setAssignedStaff(staff);
        request.setStatus(RequestStatus.ASSIGNED);
        when(lifecycleService.reject(request))
                .thenReturn(new StatusTransition(RequestStatus.ASSIGNED, RequestStatus.SUBMITTED));

        service.reject(10L, "staff@campus.edu", "  Not my area  ");

        RequestStatusChangedEvent event = publishedEvent();
        assertThat(event.to()).isEqualTo(RequestStatus.SUBMITTED);
        assertThat(event.actor()).isSameAs(staff);
        assertThat(event.remarks()).isEqualTo("Not my area");
    }

    @Test
    void anotherStaffMemberCannotRejectTheAssignment() {
        request.setAssignedStaff(staff);

        assertThatThrownBy(() -> service.reject(10L, "staff2@campus.edu", "No"))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(lifecycleService, eventPublisher);
    }

    @Test
    void rejectingAnUnassignedRequestIsForbidden() {
        assertThatThrownBy(() -> service.reject(10L, "staff@campus.edu", "No"))
                .isInstanceOf(AccessDeniedException.class);
    }
}
