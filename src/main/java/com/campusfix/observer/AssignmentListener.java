package com.campusfix.observer;

import java.time.Clock;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.campusfix.entity.Assignment;
import com.campusfix.enums.RequestStatus;
import com.campusfix.repository.AssignmentRepository;

import lombok.RequiredArgsConstructor;

/** Observer that keeps the assignments table in step with the request lifecycle. */
@Component
@RequiredArgsConstructor
public class AssignmentListener {

    private final AssignmentRepository assignmentRepository;
    private final Clock clock;

    @EventListener
    public void onStatusChanged(RequestStatusChangedEvent event) {
        if (event.from() == RequestStatus.SUBMITTED && event.to() == RequestStatus.ASSIGNED) {
            recordAssignment(event);
        } else if (event.from() == RequestStatus.ASSIGNED && event.to() == RequestStatus.IN_PROGRESS) {
            markAccepted(event);
        } else if (event.from() == RequestStatus.ASSIGNED && event.to() == RequestStatus.SUBMITTED) {
            markRejected(event);
        }
    }

    private void recordAssignment(RequestStatusChangedEvent event) {
        assignmentRepository.save(Assignment.builder()
                .request(event.request())
                .staff(event.request().getAssignedStaff())
                .assignedBy(event.actor())
                .assignedAt(clock.instant())
                .build());
    }

    /** Starting work is how a staff member accepts the assignment. */
    private void markAccepted(RequestStatusChangedEvent event) {
        assignmentRepository.findFirstByRequestIdOrderByAssignedAtDesc(event.request().getId())
                .ifPresent(assignment -> {
                    assignment.setAcceptedAt(clock.instant());
                    assignmentRepository.save(assignment);
                });
    }

    private void markRejected(RequestStatusChangedEvent event) {
        assignmentRepository.findFirstByRequestIdOrderByAssignedAtDesc(event.request().getId())
                .ifPresent(assignment -> {
                    assignment.setRejectedAt(clock.instant());
                    assignment.setRejectionReason(event.remarks());
                    assignmentRepository.save(assignment);
                });
    }
}
