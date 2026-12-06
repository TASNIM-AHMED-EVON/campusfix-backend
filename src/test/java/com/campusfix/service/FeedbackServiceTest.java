package com.campusfix.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;

import com.campusfix.dto.FeedbackRequest;
import com.campusfix.dto.FeedbackResponse;
import com.campusfix.entity.Feedback;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.exception.DuplicateResourceException;
import com.campusfix.exception.InvalidStatusTransitionException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.repository.FeedbackRepository;
import com.campusfix.repository.ServiceRequestRepository;
import com.campusfix.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class FeedbackServiceTest {

    @Mock
    private FeedbackRepository feedbackRepository;
    @Mock
    private ServiceRequestRepository requestRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RequestService requestService;

    @InjectMocks
    private FeedbackService service;

    private final User sam = User.builder().id(1L).name("Sam").email("sam@campus.edu").build();
    private final User eve = User.builder().id(2L).name("Eve").email("eve@campus.edu").build();
    private ServiceRequest request;

    @BeforeEach
    void setUp() {
        request = ServiceRequest.builder().id(10L).requester(sam).status(RequestStatus.CLOSED).build();
    }

    private void loggedInAs(User user) {
        when(requestRepository.findById(10L)).thenReturn(Optional.of(request));
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
    }

    @Test
    void theRequesterCanRateAClosedRequest() {
        loggedInAs(sam);
        when(feedbackRepository.existsByRequestId(10L)).thenReturn(false);
        when(feedbackRepository.save(any(Feedback.class))).thenAnswer(inv -> inv.getArgument(0));

        FeedbackResponse response = service.submit(10L, "sam@campus.edu", new FeedbackRequest(5, "  Quick and tidy  "));

        ArgumentCaptor<Feedback> saved = ArgumentCaptor.forClass(Feedback.class);
        verify(feedbackRepository).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(sam);
        assertThat(saved.getValue().getRequest()).isSameAs(request);
        assertThat(saved.getValue().getComment()).isEqualTo("Quick and tidy");
        assertThat(response.rating()).isEqualTo(5);
        assertThat(response.requestId()).isEqualTo(10L);
    }

    @Test
    void aBlankCommentIsStoredAsNothing() {
        loggedInAs(sam);
        when(feedbackRepository.save(any(Feedback.class))).thenAnswer(inv -> inv.getArgument(0));

        FeedbackResponse response = service.submit(10L, "sam@campus.edu", new FeedbackRequest(3, "   "));

        assertThat(response.comment()).isNull();
    }

    @Test
    void anUnknownRequestIsNotFound() {
        when(requestRepository.findById(10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submit(10L, "sam@campus.edu", new FeedbackRequest(5, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void onlyTheRequesterCanRateTheRequest() {
        loggedInAs(eve);

        assertThatThrownBy(() -> service.submit(10L, "eve@campus.edu", new FeedbackRequest(1, "Bad")))
                .isInstanceOf(AccessDeniedException.class);

        verify(feedbackRepository, never()).save(any(Feedback.class));
    }

    @Test
    void aRequestThatIsNotClosedCannotBeRated() {
        request.setStatus(RequestStatus.RESOLVED);
        loggedInAs(sam);

        assertThatThrownBy(() -> service.submit(10L, "sam@campus.edu", new FeedbackRequest(5, null)))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("rate");

        verify(feedbackRepository, never()).save(any(Feedback.class));
    }

    @Test
    void aRequestCanOnlyBeRatedOnce() {
        loggedInAs(sam);
        when(feedbackRepository.existsByRequestId(10L)).thenReturn(true);

        assertThatThrownBy(() -> service.submit(10L, "sam@campus.edu", new FeedbackRequest(5, null)))
                .isInstanceOf(DuplicateResourceException.class);

        verify(feedbackRepository, never()).save(any(Feedback.class));
    }

    @Test
    void twoSubmissionsAtTheSameMomentAreAlsoADuplicate() {
        loggedInAs(sam);
        when(feedbackRepository.save(any(Feedback.class))).thenThrow(new DataIntegrityViolationException("unique"));

        assertThatThrownBy(() -> service.submit(10L, "sam@campus.edu", new FeedbackRequest(5, null)))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void findChecksThatTheCallerMayViewTheRequestFirst() {
        Feedback feedback = Feedback.builder().id(3L).request(request).user(sam).rating(4).build();
        when(feedbackRepository.findByRequestId(10L)).thenReturn(Optional.of(feedback));

        Optional<FeedbackResponse> found = service.find(10L, "sam@campus.edu");

        verify(requestService).getById(10L, "sam@campus.edu");
        assertThat(found).get().extracting(FeedbackResponse::rating).isEqualTo(4);
    }

    @Test
    void findIsEmptyWhenNothingWasSubmittedYet() {
        when(feedbackRepository.findByRequestId(10L)).thenReturn(Optional.empty());

        assertThat(service.find(10L, "sam@campus.edu")).isEmpty();
    }

    @Test
    void findPassesOnAnAccessDeniedFromTheRequestCheck() {
        when(requestService.getById(10L, "eve@campus.edu")).thenThrow(new AccessDeniedException("You cannot view this request"));

        assertThatThrownBy(() -> service.find(10L, "eve@campus.edu")).isInstanceOf(AccessDeniedException.class);

        verify(feedbackRepository, never()).findByRequestId(any());
    }
}
