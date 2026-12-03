package com.campusfix.dto;

import java.time.Instant;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.PriorityLevel;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.Severity;

/** What the API returns for a request. Must be built inside a transaction because it reads lazy relations. */
public record RequestResponse(
        Long id,
        String title,
        String description,
        Long categoryId,
        String categoryName,
        String building,
        String floor,
        String room,
        Severity severity,
        int affectedPeople,
        int priorityScore,
        PriorityLevel priorityLevel,
        RequestStatus status,
        Long requesterId,
        String requesterName,
        Long assignedStaffId,
        String assignedStaffName,
        String resolutionNotes,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt,
        Instant closedAt) {

    public static RequestResponse from(ServiceRequest request) {
        User staff = request.getAssignedStaff();
        return new RequestResponse(
                request.getId(),
                request.getTitle(),
                request.getDescription(),
                request.getCategory().getId(),
                request.getCategory().getName(),
                request.getLocation().getBuilding(),
                request.getLocation().getFloor(),
                request.getLocation().getRoom(),
                request.getSeverity(),
                request.getAffectedPeople(),
                request.getPriorityScore(),
                request.getPriorityLevel(),
                request.getStatus(),
                request.getRequester().getId(),
                request.getRequester().getName(),
                staff == null ? null : staff.getId(),
                staff == null ? null : staff.getName(),
                request.getResolutionNotes(),
                request.getCreatedAt(),
                request.getUpdatedAt(),
                request.getResolvedAt(),
                request.getClosedAt());
    }
}
