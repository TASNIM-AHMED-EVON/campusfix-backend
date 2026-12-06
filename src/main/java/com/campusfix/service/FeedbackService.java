package com.campusfix.service;

import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusfix.dto.FeedbackRequest;
import com.campusfix.dto.FeedbackResponse;
import com.campusfix.entity.Feedback;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.exception.DuplicateResourceException;
import com.campusfix.exception.InvalidStatusTransitionException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.exception.UserNotFoundException;
import com.campusfix.repository.FeedbackRepository;
import com.campusfix.repository.ServiceRequestRepository;
import com.campusfix.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/** Star rating and comment that the requester leaves after a request is closed. */
@Service
@RequiredArgsConstructor
public class FeedbackService {

    private final FeedbackRepository feedbackRepository;
    private final ServiceRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final RequestService requestService;

    /** Only the person who reported the problem can rate it, only once, and only after the request is CLOSED. */
    @Transactional
    public FeedbackResponse submit(Long requestId, String email, FeedbackRequest dto) {
        ServiceRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found: " + requestId));
        User user = userRepository.findByEmail(email).orElseThrow(() -> new UserNotFoundException(email));

        if (!request.getRequester().getId().equals(user.getId())) {
            throw new AccessDeniedException("Only the person who reported the problem can rate it");
        }
        if (request.getStatus() != RequestStatus.CLOSED) {
            throw new InvalidStatusTransitionException(request.getStatus(), "rate");
        }
        if (feedbackRepository.existsByRequestId(requestId)) {
            throw new DuplicateResourceException("This request already has feedback");
        }

        Feedback feedback = Feedback.builder()
                .request(request)
                .user(user)
                .rating(dto.rating())
                .comment(dto.comment() == null || dto.comment().isBlank() ? null : dto.comment().trim())
                .build();
        try {
            return FeedbackResponse.from(feedbackRepository.save(feedback));
        } catch (DataIntegrityViolationException ex) {
            // Two submissions at the same moment: the UNIQUE constraint lets only one through
            throw new DuplicateResourceException("This request already has feedback");
        }
    }

    /** Anyone who may view the request may see its feedback; empty when nothing was submitted yet. */
    @Transactional(readOnly = true)
    public Optional<FeedbackResponse> find(Long requestId, String email) {
        requestService.getById(requestId, email); // throws 404 or 403
        return feedbackRepository.findByRequestId(requestId).map(FeedbackResponse::from);
    }
}
