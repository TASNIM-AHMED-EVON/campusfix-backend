package com.campusfix.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusfix.dto.RequestResponse;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RoleName;
import com.campusfix.exception.InvalidRequestException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.exception.UserNotFoundException;
import com.campusfix.observer.RequestStatusChangedEvent;
import com.campusfix.repository.ServiceRequestRepository;
import com.campusfix.repository.UserRepository;
import com.campusfix.state.StatusTransition;

import lombok.RequiredArgsConstructor;

/**
 * The assignment workflow: an admin assigns a request to a maintenance staff member,
 * and the staff member may reject it, which sends it back to the admin queue.
 * The assignments table and notifications are updated by the Observer classes through events.
 */
@Service
@RequiredArgsConstructor
public class AssignmentService {

    private final ServiceRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final RequestLifecycleService lifecycleService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public RequestResponse assign(Long requestId, Long staffId, String adminEmail) {
        User admin = findUserByEmail(adminEmail);
        ServiceRequest request = findRequest(requestId);
        User staff = userRepository.findById(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found: " + staffId));

        if (staff.getRole().getName() != RoleName.MAINTENANCE || !staff.isActive()) {
            throw new InvalidRequestException("User " + staffId + " is not an active maintenance staff member");
        }

        StatusTransition transition = lifecycleService.assign(request, staff);
        return saveAndPublish(request, transition, admin, null);
    }

    @Transactional
    public RequestResponse reject(Long requestId, String staffEmail, String reason) {
        User staff = findUserByEmail(staffEmail);
        ServiceRequest request = findRequest(requestId);

        boolean isAssignedStaff = request.getAssignedStaff() != null
                && staff.getId().equals(request.getAssignedStaff().getId());
        if (!isAssignedStaff) {
            throw new AccessDeniedException("Only the maintenance staff member assigned to this request can reject it");
        }

        StatusTransition transition = lifecycleService.reject(request);
        return saveAndPublish(request, transition, staff, reason.trim());
    }

    private RequestResponse saveAndPublish(ServiceRequest request, StatusTransition transition,
            User actor, String remarks) {
        ServiceRequest saved = requestRepository.save(request);
        eventPublisher.publishEvent(
                new RequestStatusChangedEvent(saved, transition.from(), transition.to(), actor, remarks));
        return RequestResponse.from(saved);
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email).orElseThrow(() -> new UserNotFoundException(email));
    }

    private ServiceRequest findRequest(Long id) {
        return requestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found: " + id));
    }
}
