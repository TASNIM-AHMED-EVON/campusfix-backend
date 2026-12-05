package com.campusfix.service;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusfix.dto.CreateRequestDto;
import com.campusfix.dto.RequestResponse;
import com.campusfix.entity.Category;
import com.campusfix.entity.Location;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.exception.InvalidStatusTransitionException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.exception.UserNotFoundException;
import com.campusfix.factory.RequestFactory;
import com.campusfix.observer.RequestStatusChangedEvent;
import com.campusfix.repository.AssignmentRepository;
import com.campusfix.repository.CategoryRepository;
import com.campusfix.repository.LocationRepository;
import com.campusfix.repository.NotificationRepository;
import com.campusfix.repository.ServiceRequestRepository;
import com.campusfix.repository.StatusHistoryRepository;
import com.campusfix.repository.UserRepository;
import com.campusfix.state.StatusTransition;

import lombok.RequiredArgsConstructor;

/**
 * Orchestrates creating and reading requests and moving them through their lifecycle.
 * Who may do what is decided here; the Factory, Strategy and State classes hold the other rules,
 * and every change is announced as an event for the Observer classes (history, notifications).
 */
@Service
@RequiredArgsConstructor
public class RequestService {

    private final ServiceRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final LocationRepository locationRepository;
    private final StatusHistoryRepository statusHistoryRepository;
    private final NotificationRepository notificationRepository;
    private final AssignmentRepository assignmentRepository;
    private final RequestFactory requestFactory;
    private final PriorityService priorityService;
    private final RequestLifecycleService lifecycleService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public RequestResponse create(String requesterEmail, CreateRequestDto dto) {
        User requester = findUser(requesterEmail);

        Category category = categoryRepository.findById(dto.categoryId())
                .filter(Category::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + dto.categoryId()));

        Location location = findOrCreateLocation(dto);

        ServiceRequest request = requestFactory.create(dto, requester, category, location);
        priorityService.applyPriority(request);

        ServiceRequest saved = requestRepository.save(request);
        publish(saved, new StatusTransition(null, RequestStatus.SUBMITTED), requester, null);
        return RequestResponse.from(saved);
    }

    /** Admins see every request (most urgent first), staff see what is assigned to them, users see their own. */
    @Transactional(readOnly = true)
    public List<RequestResponse> list(String email, RequestStatus statusFilter) {
        User user = findUser(email);

        List<ServiceRequest> requests = switch (user.getRole().getName()) {
            case ADMIN -> requestRepository.findAll(
                    Sort.by(Sort.Direction.DESC, "priorityScore").and(Sort.by(Sort.Direction.ASC, "createdAt")));
            case MAINTENANCE -> requestRepository.findByAssignedStaffIdOrderByCreatedAtDesc(user.getId());
            case USER -> requestRepository.findByRequesterIdOrderByCreatedAtDesc(user.getId());
        };

        return requests.stream()
                .filter(request -> statusFilter == null || request.getStatus() == statusFilter)
                .map(RequestResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public RequestResponse getById(Long id, String email) {
        User user = findUser(email);
        ServiceRequest request = findRequest(id);

        boolean allowed = isAdmin(user) || isRequester(user, request) || isAssignedStaff(user, request);
        if (!allowed) {
            throw new AccessDeniedException("You cannot view this request");
        }
        return RequestResponse.from(request);
    }

    /** The requester can correct their request until an admin assigns it; the priority is recalculated. */
    @Transactional
    public RequestResponse update(Long id, String requesterEmail, CreateRequestDto dto) {
        ServiceRequest request = findRequest(id);
        User requester = findUser(requesterEmail);
        requireRequester(requester, request);
        if (request.getStatus() != RequestStatus.SUBMITTED) {
            throw new InvalidStatusTransitionException(request.getStatus(), "edit");
        }

        Category category = categoryRepository.findById(dto.categoryId())
                .filter(Category::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + dto.categoryId()));
        Location location = findOrCreateLocation(dto);

        requestFactory.update(request, dto, category, location);
        priorityService.applyPriority(request);
        return RequestResponse.from(requestRepository.save(request));
    }

    /**
     * Deletes a request together with its history, notifications and assignments.
     * A requester may withdraw their own request only while it is still SUBMITTED; an admin may delete any request.
     */
    @Transactional
    public void delete(Long id, String email) {
        ServiceRequest request = findRequest(id);
        User user = findUser(email);

        if (!isAdmin(user)) {
            requireRequester(user, request);
            if (request.getStatus() != RequestStatus.SUBMITTED) {
                throw new InvalidStatusTransitionException(request.getStatus(), "delete");
            }
        }

        statusHistoryRepository.deleteByRequestId(id);
        notificationRepository.deleteByRequestId(id);
        assignmentRepository.deleteByRequestId(id);
        requestRepository.delete(request);
    }

    @Transactional
    public RequestResponse startWork(Long id, String staffEmail) {
        ServiceRequest request = findRequest(id);
        User staff = findUser(staffEmail);
        requireAssignedStaff(staff, request);

        StatusTransition transition = lifecycleService.startWork(request);
        return saveAndPublish(request, transition, staff, null);
    }

    @Transactional
    public RequestResponse resolve(Long id, String staffEmail, String notes) {
        ServiceRequest request = findRequest(id);
        User staff = findUser(staffEmail);
        requireAssignedStaff(staff, request);

        StatusTransition transition = lifecycleService.resolve(request, notes);
        return saveAndPublish(request, transition, staff, notes);
    }

    /** The requester confirms the repair, which closes the request. */
    @Transactional
    public RequestResponse confirmResolution(Long id, String requesterEmail) {
        ServiceRequest request = findRequest(id);
        User requester = findUser(requesterEmail);
        requireRequester(requester, request);

        StatusTransition transition = lifecycleService.close(request);
        return saveAndPublish(request, transition, requester, null);
    }

    /** The requester says the problem is not fixed, which sends the request back to the admin. */
    @Transactional
    public RequestResponse reportProblem(Long id, String requesterEmail) {
        ServiceRequest request = findRequest(id);
        User requester = findUser(requesterEmail);
        requireRequester(requester, request);

        StatusTransition transition = lifecycleService.reopen(request);
        return saveAndPublish(request, transition, requester, null);
    }

    private RequestResponse saveAndPublish(ServiceRequest request, StatusTransition transition,
            User actor, String remarks) {
        ServiceRequest saved = requestRepository.save(request);
        publish(saved, transition, actor, remarks);
        return RequestResponse.from(saved);
    }

    private void publish(ServiceRequest request, StatusTransition transition, User actor, String remarks) {
        eventPublisher.publishEvent(
                new RequestStatusChangedEvent(request, transition.from(), transition.to(), actor, remarks));
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email).orElseThrow(() -> new UserNotFoundException(email));
    }

    private ServiceRequest findRequest(Long id) {
        return requestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found: " + id));
    }

    /** Reuses a location with the same building, floor and room; a missing floor or room is stored as empty text. */
    private Location findOrCreateLocation(CreateRequestDto dto) {
        String building = dto.building().trim();
        String floor = clean(dto.floor());
        String room = clean(dto.room());

        return locationRepository
                .findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase(building, floor, room)
                .orElseGet(() -> locationRepository.save(
                        Location.builder().building(building).floor(floor).room(room).build()));
    }

    private String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean isAdmin(User user) {
        return user.getRole().getName() == RoleName.ADMIN;
    }

    private boolean isRequester(User user, ServiceRequest request) {
        return user.getId().equals(request.getRequester().getId());
    }

    private boolean isAssignedStaff(User user, ServiceRequest request) {
        return request.getAssignedStaff() != null && user.getId().equals(request.getAssignedStaff().getId());
    }

    private void requireRequester(User user, ServiceRequest request) {
        if (!isRequester(user, request)) {
            throw new AccessDeniedException("Only the person who submitted this request can do this");
        }
    }

    private void requireAssignedStaff(User user, ServiceRequest request) {
        if (!isAssignedStaff(user, request)) {
            throw new AccessDeniedException("Only the maintenance staff member assigned to this request can do this");
        }
    }
}
