package com.campusfix.service;

import static org.mockito.Mockito.inOrder;
import org.mockito.InOrder;
import com.campusfix.repository.StatusHistoryRepository;
import com.campusfix.repository.NotificationRepository;
import com.campusfix.repository.AssignmentRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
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
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;

import org.springframework.context.ApplicationEventPublisher;

import com.campusfix.dto.CreateRequestDto;
import com.campusfix.dto.RequestResponse;
import com.campusfix.entity.Category;
import com.campusfix.entity.Location;
import com.campusfix.entity.Role;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.enums.Severity;
import com.campusfix.exception.InvalidStatusTransitionException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.factory.RequestFactory;
import com.campusfix.observer.RequestStatusChangedEvent;
import com.campusfix.repository.CategoryRepository;
import com.campusfix.repository.LocationRepository;
import com.campusfix.repository.ServiceRequestRepository;
import com.campusfix.repository.UserRepository;
import com.campusfix.state.StatusTransition;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RequestServiceTest {

    @Mock
    private ServiceRequestRepository requestRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private LocationRepository locationRepository;
    @Mock
    private StatusHistoryRepository statusHistoryRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private AssignmentRepository assignmentRepository;
    @Mock
    private RequestFactory requestFactory;
    @Mock
    private PriorityService priorityService;
    @Mock
    private RequestLifecycleService lifecycleService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private RequestService service;

    private User sam;
    private User otherUser;
    private User staff;
    private User otherStaff;
    private User admin;
    private Category network;
    private Location lab;
    private ServiceRequest request;

    private User user(long id, String email, RoleName role) {
        return User.builder().id(id).name("User " + id).email(email).password("HASHED")
                .role(Role.builder().id(id).name(role).build()).build();
    }

    @BeforeEach
    void setUp() {
        sam = user(1L, "sam@campus.edu", RoleName.USER);
        otherUser = user(2L, "other@campus.edu", RoleName.USER);
        staff = user(7L, "staff@campus.edu", RoleName.MAINTENANCE);
        otherStaff = user(8L, "staff2@campus.edu", RoleName.MAINTENANCE);
        admin = user(3L, "admin@campus.edu", RoleName.ADMIN);
        for (User u : List.of(sam, otherUser, staff, otherStaff, admin)) {
            when(userRepository.findByEmail(u.getEmail())).thenReturn(Optional.of(u));
        }

        network = Category.builder().id(1L).name("NETWORK").build();
        lab = Location.builder().id(1L).building("CSE Building").floor("2").room("Lab 2").build();
        request = ServiceRequest.builder().id(10L).requester(sam).category(network).location(lab)
                .title("Wi-Fi down").description("Wi-Fi is not working in the lab")
                .severity(Severity.HIGH).affectedPeople(45).assignedStaff(staff)
                .status(RequestStatus.ASSIGNED).build();

        when(requestRepository.findById(10L)).thenReturn(Optional.of(request));
        when(requestRepository.save(any(ServiceRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        when(lifecycleService.startWork(any(ServiceRequest.class)))
                .thenReturn(new StatusTransition(RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS));
        when(lifecycleService.resolve(any(ServiceRequest.class), any()))
                .thenReturn(new StatusTransition(RequestStatus.IN_PROGRESS, RequestStatus.RESOLVED));
        when(lifecycleService.close(any(ServiceRequest.class)))
                .thenReturn(new StatusTransition(RequestStatus.RESOLVED, RequestStatus.CLOSED));
        when(lifecycleService.reopen(any(ServiceRequest.class)))
                .thenReturn(new StatusTransition(RequestStatus.RESOLVED, RequestStatus.SUBMITTED));
    }

    private RequestStatusChangedEvent publishedEvent() {
        ArgumentCaptor<RequestStatusChangedEvent> captor = ArgumentCaptor.forClass(RequestStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        return captor.getValue();
    }

    private CreateRequestDto createDto(String floor, String room) {
        return new CreateRequestDto(1L, "Wi-Fi down", "Wi-Fi is not working in the lab",
                "CSE Building", floor, room, Severity.HIGH, 45);
    }

    // ---------- create ----------

    @Test
    void createBuildsTheRequestWithTheFactoryCalculatesPriorityAndSaves() {
        CreateRequestDto dto = createDto("2", "Lab 2");
        ServiceRequest built = ServiceRequest.builder().requester(sam).category(network).location(lab)
                .title("Wi-Fi down").description("Wi-Fi is not working in the lab")
                .severity(Severity.HIGH).affectedPeople(45).build();
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(network));
        when(locationRepository.findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase(
                "CSE Building", "2", "Lab 2")).thenReturn(Optional.of(lab));
        when(requestFactory.create(dto, sam, network, lab)).thenReturn(built);

        RequestResponse response = service.create("sam@campus.edu", dto);

        verify(priorityService).applyPriority(built);
        verify(requestRepository).save(built);
        assertThat(response.title()).isEqualTo("Wi-Fi down");
        assertThat(response.status()).isEqualTo(RequestStatus.SUBMITTED);
    }

    @Test
    void createReusesAnExistingLocation() {
        CreateRequestDto dto = createDto("2", "Lab 2");
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(network));
        when(locationRepository.findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase(
                "CSE Building", "2", "Lab 2")).thenReturn(Optional.of(lab));
        when(requestFactory.create(dto, sam, network, lab)).thenReturn(request);

        service.create("sam@campus.edu", dto);

        verify(locationRepository, never()).save(any(Location.class));
    }

    @Test
    void createSavesANewLocationWithEmptyTextForAMissingFloorAndRoom() {
        CreateRequestDto dto = createDto(null, "   ");
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(network));
        when(locationRepository.findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase(
                "CSE Building", "", "")).thenReturn(Optional.empty());
        when(locationRepository.save(any(Location.class))).thenAnswer(inv -> inv.getArgument(0));
        when(requestFactory.create(any(), any(), any(), any())).thenReturn(request);

        service.create("sam@campus.edu", dto);

        ArgumentCaptor<Location> saved = ArgumentCaptor.forClass(Location.class);
        verify(locationRepository).save(saved.capture());
        assertThat(saved.getValue().getBuilding()).isEqualTo("CSE Building");
        assertThat(saved.getValue().getFloor()).isEmpty();
        assertThat(saved.getValue().getRoom()).isEmpty();
    }

    @Test
    void createRejectsAnUnknownCategory() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create("sam@campus.edu", createDto("2", "Lab 2")))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(requestRepository, never()).save(any(ServiceRequest.class));
    }

    @Test
    void createRejectsAnInactiveCategory() {
        network.setActive(false);
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(network));

        assertThatThrownBy(() -> service.create("sam@campus.edu", createDto("2", "Lab 2")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- read ----------

    @Test
    void theRequesterCanViewTheirRequest() {
        assertThat(service.getById(10L, "sam@campus.edu").id()).isEqualTo(10L);
    }

    @Test
    void theAssignedStaffMemberCanViewTheRequest() {
        assertThat(service.getById(10L, "staff@campus.edu").id()).isEqualTo(10L);
    }

    @Test
    void anAdminCanViewAnyRequest() {
        assertThat(service.getById(10L, "admin@campus.edu").id()).isEqualTo(10L);
    }

    @Test
    void anotherUserCannotViewTheRequest() {
        assertThatThrownBy(() -> service.getById(10L, "other@campus.edu"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void unassignedStaffCannotViewTheRequest() {
        assertThatThrownBy(() -> service.getById(10L, "staff2@campus.edu"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void viewingAMissingRequestIsNotFound() {
        assertThatThrownBy(() -> service.getById(99L, "sam@campus.edu"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aUserListsOnlyTheirOwnRequests() {
        when(requestRepository.findByRequesterIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(request));

        List<RequestResponse> result = service.list("sam@campus.edu", null);

        assertThat(result).hasSize(1);
        verify(requestRepository, never()).findAll(any(Sort.class));
    }

    @Test
    void staffListOnlyTheRequestsAssignedToThem() {
        when(requestRepository.findByAssignedStaffIdOrderByCreatedAtDesc(7L)).thenReturn(List.of(request));

        assertThat(service.list("staff@campus.edu", null)).hasSize(1);
    }

    @Test
    void anAdminListsEveryRequestMostUrgentFirst() {
        when(requestRepository.findAll(any(Sort.class))).thenReturn(List.of(request));

        assertThat(service.list("admin@campus.edu", null)).hasSize(1);
        verify(requestRepository).findAll(any(Sort.class));
    }

    @Test
    void listCanBeFilteredByStatus() {
        when(requestRepository.findByRequesterIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(request));

        assertThat(service.list("sam@campus.edu", RequestStatus.ASSIGNED)).hasSize(1);
        assertThat(service.list("sam@campus.edu", RequestStatus.CLOSED)).isEmpty();
    }

    // ---------- lifecycle actions ----------

    @Test
    void theAssignedStaffMemberCanStartWork() {
        service.startWork(10L, "staff@campus.edu");

        verify(lifecycleService).startWork(request);
        verify(requestRepository).save(request);
    }

    @Test
    void otherStaffCannotStartWork() {
        assertThatThrownBy(() -> service.startWork(10L, "staff2@campus.edu"))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(lifecycleService);
    }

    @Test
    void theAssignedStaffMemberResolvesWithNotes() {
        service.resolve(10L, "staff@campus.edu", "Network switch replaced");

        verify(lifecycleService).resolve(request, "Network switch replaced");
        verify(requestRepository).save(request);
    }

    @Test
    void theRequesterConfirmsTheResolution() {
        service.confirmResolution(10L, "sam@campus.edu");

        verify(lifecycleService).close(request);
        verify(requestRepository).save(request);
    }

    @Test
    void onlyTheRequesterCanConfirmTheResolution() {
        assertThatThrownBy(() -> service.confirmResolution(10L, "other@campus.edu"))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(lifecycleService);
    }

    @Test
    void theRequesterCanReportThatTheProblemIsNotFixed() {
        service.reportProblem(10L, "sam@campus.edu");

        verify(lifecycleService).reopen(request);
    }

    @Test
    void anInvalidTransitionIsNotSaved() {
        when(lifecycleService.close(request))
                .thenThrow(new InvalidStatusTransitionException(RequestStatus.ASSIGNED, "close"));

        assertThatThrownBy(() -> service.confirmResolution(10L, "sam@campus.edu"))
                .isInstanceOf(InvalidStatusTransitionException.class);

        verify(requestRepository, never()).save(any(ServiceRequest.class));
    }

    // ---------- events for the Observer classes ----------

    @Test
    void creatingARequestAnnouncesItWithNoPreviousStatus() {
        CreateRequestDto dto = createDto("2", "Lab 2");
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(network));
        when(locationRepository.findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase(
                "CSE Building", "2", "Lab 2")).thenReturn(Optional.of(lab));
        when(requestFactory.create(dto, sam, network, lab)).thenReturn(request);

        service.create("sam@campus.edu", dto);

        RequestStatusChangedEvent event = publishedEvent();
        assertThat(event.from()).isNull();
        assertThat(event.to()).isEqualTo(RequestStatus.SUBMITTED);
        assertThat(event.actor()).isSameAs(sam);
    }

    @Test
    void startingWorkAnnouncesTheChangeWithTheStaffMemberAsActor() {
        service.startWork(10L, "staff@campus.edu");

        RequestStatusChangedEvent event = publishedEvent();
        assertThat(event.from()).isEqualTo(RequestStatus.ASSIGNED);
        assertThat(event.to()).isEqualTo(RequestStatus.IN_PROGRESS);
        assertThat(event.actor()).isSameAs(staff);
    }

    @Test
    void resolvingAnnouncesTheChangeWithTheRepairNotesAsRemarks() {
        service.resolve(10L, "staff@campus.edu", "Network switch replaced");

        RequestStatusChangedEvent event = publishedEvent();
        assertThat(event.to()).isEqualTo(RequestStatus.RESOLVED);
        assertThat(event.remarks()).isEqualTo("Network switch replaced");
    }

    @Test
    void confirmingAnnouncesTheChangeWithTheRequesterAsActor() {
        service.confirmResolution(10L, "sam@campus.edu");

        RequestStatusChangedEvent event = publishedEvent();
        assertThat(event.to()).isEqualTo(RequestStatus.CLOSED);
        assertThat(event.actor()).isSameAs(sam);
    }

    @Test
    void reportingAProblemAnnouncesTheReturnToSubmitted() {
        service.reportProblem(10L, "sam@campus.edu");

        RequestStatusChangedEvent event = publishedEvent();
        assertThat(event.from()).isEqualTo(RequestStatus.RESOLVED);
        assertThat(event.to()).isEqualTo(RequestStatus.SUBMITTED);
    }

    @Test
    void aFailedTransitionAnnouncesNothing() {
        when(lifecycleService.close(request))
                .thenThrow(new InvalidStatusTransitionException(RequestStatus.ASSIGNED, "close"));

        assertThatThrownBy(() -> service.confirmResolution(10L, "sam@campus.edu"))
                .isInstanceOf(InvalidStatusTransitionException.class);

        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    // ---------- update ----------

    @Test
    void theRequesterCanEditASubmittedRequestAndItsPriorityIsRecalculated() {
        request.setStatus(RequestStatus.SUBMITTED);
        CreateRequestDto dto = createDto("2", "Lab 2");
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(network));
        when(locationRepository.findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase(
                "CSE Building", "2", "Lab 2")).thenReturn(Optional.of(lab));

        RequestResponse response = service.update(10L, "sam@campus.edu", dto);

        verify(requestFactory).update(request, dto, network, lab);
        verify(priorityService).applyPriority(request);
        verify(requestRepository).save(request);
        assertThat(response.id()).isEqualTo(10L);
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void onlyTheRequesterCanEditTheirRequest() {
        request.setStatus(RequestStatus.SUBMITTED);

        assertThatThrownBy(() -> service.update(10L, "other@campus.edu", createDto("2", "Lab 2")))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(requestFactory);
    }

    @Test
    void anAdminCannotEditSomeoneElsesRequest() {
        request.setStatus(RequestStatus.SUBMITTED);

        assertThatThrownBy(() -> service.update(10L, "admin@campus.edu", createDto("2", "Lab 2")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void aRequestCannotBeEditedOnceItIsAssigned() {
        assertThatThrownBy(() -> service.update(10L, "sam@campus.edu", createDto("2", "Lab 2")))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("edit");

        verifyNoInteractions(requestFactory);
        verify(requestRepository, never()).save(any(ServiceRequest.class));
    }

    @Test
    void editingToAnInactiveCategoryIsRejected() {
        request.setStatus(RequestStatus.SUBMITTED);
        network.setActive(false);
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(network));

        assertThatThrownBy(() -> service.update(10L, "sam@campus.edu", createDto("2", "Lab 2")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void editingAnUnknownRequestIsNotFound() {
        when(requestRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L, "sam@campus.edu", createDto("2", "Lab 2")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- delete ----------

    @Test
    void theRequesterCanWithdrawASubmittedRequestAndItsRelatedRowsAreRemovedFirst() {
        request.setStatus(RequestStatus.SUBMITTED);

        service.delete(10L, "sam@campus.edu");

        InOrder order = inOrder(statusHistoryRepository, notificationRepository, assignmentRepository, requestRepository);
        order.verify(statusHistoryRepository).deleteByRequestId(10L);
        order.verify(notificationRepository).deleteByRequestId(10L);
        order.verify(assignmentRepository).deleteByRequestId(10L);
        order.verify(requestRepository).delete(request);
    }

    @Test
    void aRequesterCannotDeleteARequestThatIsAlreadyAssigned() {
        assertThatThrownBy(() -> service.delete(10L, "sam@campus.edu"))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("delete");

        verify(requestRepository, never()).delete(any(ServiceRequest.class));
    }

    @Test
    void anotherUserCannotDeleteTheRequest() {
        request.setStatus(RequestStatus.SUBMITTED);

        assertThatThrownBy(() -> service.delete(10L, "other@campus.edu"))
                .isInstanceOf(AccessDeniedException.class);

        verify(requestRepository, never()).delete(any(ServiceRequest.class));
    }

    @Test
    void assignedStaffCannotDeleteTheRequest() {
        assertThatThrownBy(() -> service.delete(10L, "staff@campus.edu"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void anAdminCanDeleteARequestInAnyStatus() {
        service.delete(10L, "admin@campus.edu");

        verify(statusHistoryRepository).deleteByRequestId(10L);
        verify(notificationRepository).deleteByRequestId(10L);
        verify(assignmentRepository).deleteByRequestId(10L);
        verify(requestRepository).delete(request);
    }

    @Test
    void deletingAnUnknownRequestIsNotFound() {
        when(requestRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(99L, "admin@campus.edu"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
