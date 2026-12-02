package com.campusfix.service;

import java.util.List;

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
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.exception.UserNotFoundException;
import com.campusfix.factory.RequestFactory;
import com.campusfix.repository.CategoryRepository;
import com.campusfix.repository.LocationRepository;
import com.campusfix.repository.ServiceRequestRepository;
import com.campusfix.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * Orchestrates creating and reading requests and moving them through their lifecycle.
 * Who may do what is decided here; the Factory, Strategy and State classes hold the other rules.
 */
@Service
@RequiredArgsConstructor
public class RequestService {

    private final ServiceRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final LocationRepository locationRepository;
    private final RequestFactory requestFactory;
    private final PriorityService priorityService;
    private final RequestLifecycleService lifecycleService;

    @Transactional
    public RequestResponse create(String requesterEmail, CreateRequestDto dto) {
        User requester = findUser(requesterEmail);

        Category category = categoryRepository.findById(dto.categoryId())
                .filter(Category::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + dto.categoryId()));

        Location location = findOrCreateLocation(dto);

        ServiceRequest request = requestFactory.create(dto, requester, category, location);
        priorityService.applyPriority(request);

        return RequestResponse.from(requestRepository.save(request));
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

    @Transactional
    public RequestResponse startWork(Long id, String staffEmail) {
        ServiceRequest request = findRequest(id);
        requireAssignedStaff(findUser(staffEmail), request);

        lifecycleService.startWork(request);
        return RequestResponse.from(requestRepository.save(request));
    }

    @Transactional
    public RequestResponse resolve(Long id, String staffEmail, String notes) {
        ServiceRequest request = findRequest(id);
        requireAssignedStaff(findUser(staffEmail), request);

        lifecycleService.resolve(request, notes);
        return RequestResponse.from(requestRepository.save(request));
    }

    /** The requester confirms the repair, which closes the request. */
    @Transactional
    public RequestResponse confirmResolution(Long id, String requesterEmail) {
        ServiceRequest request = findRequest(id);
        requireRequester(findUser(requesterEmail), request);

        lifecycleService.close(request);
        return RequestResponse.from(requestRepository.save(request));
    }

    /** The requester says the problem is not fixed, which sends the request back to the admin. */
    @Transactional
    public RequestResponse reportProblem(Long id, String requesterEmail) {
        ServiceRequest request = findRequest(id);
        requireRequester(findUser(requesterEmail), request);

        lifecycleService.reopen(request);
        return RequestResponse.from(requestRepository.save(request));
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
        return user.getRole().getName() == com.campusfix.enums.RoleName.ADMIN;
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
